package com.learningos.planning.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.planning.api.PlanningCycleQueryApi;
import com.learningos.planning.dto.AttachTasksRequest;
import com.learningos.planning.dto.CreateCycleRequest;
import com.learningos.planning.dto.RolloverCycleRequest;
import com.learningos.planning.dto.UpdateCycleRequest;
import com.learningos.planning.entity.LearningCycleEntity;
import com.learningos.planning.mapper.LearningCycleMapper;
import com.learningos.planning.vo.CycleRolloverResponse;
import com.learningos.planning.vo.LearningCycleResponse;
import com.learningos.planning.vo.PlanningTaskSummaryResponse;
import com.learningos.task.api.TaskPlanningAccessApi;
import com.learningos.task.api.TaskPlanningSummary;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CycleService implements PlanningCycleQueryApi {

    private static final Set<String> VALID_STATUSES = Set.of("upcoming", "active", "completed");

    private final LearningCycleMapper cycleMapper;
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final TaskPlanningAccessApi taskPlanningAccessApi;
    private final ActivityLogApi activityLogApi;

    public CycleService(
            LearningCycleMapper cycleMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            TaskPlanningAccessApi taskPlanningAccessApi,
            ActivityLogApi activityLogApi
    ) {
        this.cycleMapper = cycleMapper;
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.taskPlanningAccessApi = taskPlanningAccessApi;
        this.activityLogApi = activityLogApi;
    }

    @Override
    public List<LearningCycleResponse> listCycles(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<LearningCycleEntity> cycles = cycleMapper.findByWorkspaceOrdered(workspaceId);
        if (cycles.isEmpty()) {
            return List.of();
        }

        List<LearningCycleMapper.CycleTaskLinkRow> links = cycleMapper.findAllLinksByWorkspace(workspaceId);
        Map<UUID, List<UUID>> taskIdsByCycle = new LinkedHashMap<>();
        Set<UUID> allTaskIds = new LinkedHashSet<>();
        for (LearningCycleMapper.CycleTaskLinkRow link : links) {
            taskIdsByCycle.computeIfAbsent(link.getCycleId(), k -> new ArrayList<>()).add(link.getTaskId());
            allTaskIds.add(link.getTaskId());
        }

        Map<UUID, TaskPlanningSummary> taskMap = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, allTaskIds);

        List<LearningCycleResponse> result = new ArrayList<>(cycles.size());
        for (LearningCycleEntity cycle : cycles) {
            List<UUID> attachedIds = taskIdsByCycle.getOrDefault(cycle.getId(), List.of());
            result.add(toResponse(cycle, attachedIds, taskMap));
        }
        return result;
    }

    @Transactional
    public LearningCycleResponse createCycle(UUID workspaceId, CreateCycleRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        validateDateRange(request.startDate(), request.endDate());
        String status = normalizeStatus(request.status(), "active");

        LearningCycleEntity entity = new LearningCycleEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setName(request.name().trim());
        entity.setGoal(normalizeOptionalText(request.goal()));
        entity.setStartDate(request.startDate());
        entity.setEndDate(request.endDate());
        entity.setStatus(status);
        entity.setVersion(0L);
        cycleMapper.insert(entity);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.created",
                "learning_cycle",
                entity.getId(),
                Map.of("name", entity.getName(), "status", entity.getStatus())
        );

        return toResponse(entity, List.of(), Map.of());
    }

    @Transactional
    public LearningCycleResponse updateCycle(UUID workspaceId, UUID cycleId, UpdateCycleRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningCycleEntity entity = requireCycle(workspaceId, cycleId);
        if (request.version() != null && !request.version().equals(entity.getVersion())) {
            throw new ConflictException("Cycle version conflict");
        }

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Cycle name must not be blank");
            }
            entity.setName(trimmed);
        }
        if (request.goal() != null) {
            entity.setGoal(normalizeOptionalText(request.goal()));
        }
        LocalDate nextStart = request.startDate() != null ? request.startDate() : entity.getStartDate();
        LocalDate nextEnd = request.endDate() != null ? request.endDate() : entity.getEndDate();
        validateDateRange(nextStart, nextEnd);
        entity.setStartDate(nextStart);
        entity.setEndDate(nextEnd);

        if (request.status() != null) {
            entity.setStatus(normalizeStatus(request.status(), entity.getStatus()));
        }

        int updated = cycleMapper.updateById(entity);
        if (updated == 0) {
            throw new ConflictException("Cycle version conflict");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.updated",
                "learning_cycle",
                entity.getId(),
                Map.of("name", entity.getName(), "status", entity.getStatus())
        );

        return loadSingleResponse(workspaceId, entity.getId());
    }

    @Transactional
    public void deleteCycle(UUID workspaceId, UUID cycleId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningCycleEntity entity = requireCycle(workspaceId, cycleId);
        cycleMapper.deleteById(entity.getId());

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.deleted",
                "learning_cycle",
                entity.getId(),
                Map.of("name", entity.getName())
        );
    }

    @Transactional
    public LearningCycleResponse attachTasks(UUID workspaceId, UUID cycleId, AttachTasksRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningCycleEntity cycle = requireCycle(workspaceId, cycleId);
        Set<UUID> uniqueTaskIds = new LinkedHashSet<>(request.taskIds());
        Map<UUID, TaskPlanningSummary> activeTasks = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, uniqueTaskIds);
        for (UUID taskId : uniqueTaskIds) {
            if (!activeTasks.containsKey(taskId)) {
                throw new ResourceNotFoundException("Task not found in workspace: " + taskId);
            }
        }

        Instant now = Instant.now();
        int attachedCount = 0;
        for (UUID taskId : uniqueTaskIds) {
            attachedCount += cycleMapper.insertCycleTaskIgnoreConflict(workspaceId, cycle.getId(), taskId, now);
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.tasks_attached",
                "learning_cycle",
                cycle.getId(),
                Map.of("name", cycle.getName(), "attachedCount", attachedCount, "requestedCount", uniqueTaskIds.size())
        );

        return loadSingleResponse(workspaceId, cycle.getId());
    }

    @Transactional
    public void detachTask(UUID workspaceId, UUID cycleId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningCycleEntity cycle = requireCycle(workspaceId, cycleId);
        cycleMapper.deleteCycleTask(workspaceId, cycle.getId(), taskId);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.task_detached",
                "learning_cycle",
                cycle.getId(),
                Map.of("name", cycle.getName(), "taskId", taskId.toString())
        );
    }

    @Transactional
    public CycleRolloverResponse rolloverCycle(UUID workspaceId, UUID sourceCycleId, RolloverCycleRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        if (sourceCycleId.equals(request.targetCycleId())) {
            throw new IllegalArgumentException("Source and target cycles must be different");
        }

        LearningCycleEntity source = requireCycle(workspaceId, sourceCycleId);
        LearningCycleEntity target = requireCycle(workspaceId, request.targetCycleId());

        List<UUID> sourceTaskIds = cycleMapper.findTaskIdsByCycleId(workspaceId, source.getId());
        Map<UUID, TaskPlanningSummary> summaries = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, sourceTaskIds);

        Instant now = Instant.now();
        int rolledOverCount = 0;
        for (UUID taskId : sourceTaskIds) {
            TaskPlanningSummary summary = summaries.get(taskId);
            if (summary == null || summary.isDone() || summary.isCanceled()) {
                continue;
            }
            rolledOverCount += cycleMapper.insertCycleTaskIgnoreConflict(workspaceId, target.getId(), taskId, now);
        }

        if (Boolean.TRUE.equals(request.markSourceCompleted()) && !"completed".equals(source.getStatus())) {
            source.setStatus("completed");
            int updated = cycleMapper.updateById(source);
            if (updated == 0) {
                throw new ConflictException("Cycle version conflict");
            }
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_cycle.rolled_over",
                "learning_cycle",
                source.getId(),
                Map.of(
                        "sourceCycleId", source.getId().toString(),
                        "targetCycleId", target.getId().toString(),
                        "rolledOverCount", rolledOverCount,
                        "sourceStatus", source.getStatus()
                )
        );

        return new CycleRolloverResponse(source.getId(), target.getId(), rolledOverCount, source.getStatus());
    }

    private LearningCycleResponse loadSingleResponse(UUID workspaceId, UUID cycleId) {
        LearningCycleEntity entity = requireCycle(workspaceId, cycleId);
        List<UUID> taskIds = cycleMapper.findTaskIdsByCycleId(workspaceId, cycleId);
        Map<UUID, TaskPlanningSummary> taskMap = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, taskIds);
        return toResponse(entity, taskIds, taskMap);
    }

    private LearningCycleEntity requireCycle(UUID workspaceId, UUID cycleId) {
        LearningCycleEntity entity = cycleMapper.findByIdAndWorkspace(cycleId, workspaceId);
        if (entity == null) {
            throw new ResourceNotFoundException("Learning cycle not found in workspace");
        }
        return entity;
    }

    private static LearningCycleResponse toResponse(
            LearningCycleEntity cycle,
            List<UUID> attachedTaskIds,
            Map<UUID, TaskPlanningSummary> taskMap
    ) {
        List<PlanningTaskSummaryResponse> tasks = new ArrayList<>();
        int doneCount = 0;
        for (UUID taskId : attachedTaskIds) {
            TaskPlanningSummary summary = taskMap.get(taskId);
            if (summary == null) {
                continue;
            }
            tasks.add(PlanningTaskSummaryResponse.fromSummary(summary));
            if (summary.isDone()) {
                doneCount++;
            }
        }
        return new LearningCycleResponse(
                cycle.getId(),
                cycle.getWorkspaceId(),
                cycle.getName(),
                cycle.getGoal(),
                cycle.getStartDate(),
                cycle.getEndDate(),
                cycle.getStatus(),
                tasks.size(),
                doneCount,
                tasks,
                cycle.getVersion() != null ? cycle.getVersion() : 0L,
                cycle.getCreatedAt(),
                cycle.getUpdatedAt()
        );
    }

    private static void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("startDate and endDate are required");
        }
        if (startDate.isAfter(endDate)) {
            throw new IllegalArgumentException("startDate must be on or before endDate");
        }
    }

    private static String normalizeStatus(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!VALID_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException("Invalid cycle status: " + raw + " (expected upcoming, active, or completed)");
        }
        return normalized;
    }

    private static String normalizeOptionalText(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
