package com.learningos.planning.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.planning.dto.AttachTasksRequest;
import com.learningos.planning.dto.CreateMilestoneRequest;
import com.learningos.planning.dto.UpdateMilestoneRequest;
import com.learningos.planning.entity.LearningMilestoneEntity;
import com.learningos.planning.mapper.LearningMilestoneMapper;
import com.learningos.planning.vo.LearningMilestoneResponse;
import com.learningos.planning.vo.PlanningTaskSummaryResponse;
import com.learningos.task.api.TaskPlanningAccessApi;
import com.learningos.task.api.TaskPlanningSummary;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class MilestoneService {

    private final LearningMilestoneMapper milestoneMapper;
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final TaskPlanningAccessApi taskPlanningAccessApi;
    private final ActivityLogApi activityLogApi;

    public MilestoneService(
            LearningMilestoneMapper milestoneMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            TaskPlanningAccessApi taskPlanningAccessApi,
            ActivityLogApi activityLogApi
    ) {
        this.milestoneMapper = milestoneMapper;
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.taskPlanningAccessApi = taskPlanningAccessApi;
        this.activityLogApi = activityLogApi;
    }

    public List<LearningMilestoneResponse> listMilestones(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<LearningMilestoneEntity> milestones = milestoneMapper.findByWorkspaceOrdered(workspaceId);
        if (milestones.isEmpty()) {
            return List.of();
        }

        List<LearningMilestoneMapper.MilestoneTaskLinkRow> links = milestoneMapper.findAllLinksByWorkspace(workspaceId);
        Map<UUID, List<UUID>> taskIdsByMilestone = new LinkedHashMap<>();
        Set<UUID> allTaskIds = new LinkedHashSet<>();
        for (LearningMilestoneMapper.MilestoneTaskLinkRow link : links) {
            taskIdsByMilestone.computeIfAbsent(link.getMilestoneId(), k -> new ArrayList<>()).add(link.getTaskId());
            allTaskIds.add(link.getTaskId());
        }

        Map<UUID, TaskPlanningSummary> taskMap = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, allTaskIds);

        List<LearningMilestoneResponse> result = new ArrayList<>(milestones.size());
        for (LearningMilestoneEntity milestone : milestones) {
            List<UUID> attachedIds = taskIdsByMilestone.getOrDefault(milestone.getId(), List.of());
            result.add(toResponse(milestone, attachedIds, taskMap));
        }
        return result;
    }

    @Transactional
    public LearningMilestoneResponse createMilestone(UUID workspaceId, CreateMilestoneRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningMilestoneEntity entity = new LearningMilestoneEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setName(request.name().trim());
        entity.setDescription(normalizeOptionalText(request.description()));
        entity.setTargetDate(request.targetDate());
        entity.setCompletedAt(null);
        entity.setSort(request.sort() != null ? request.sort() : 0);
        entity.setVersion(0L);
        milestoneMapper.insert(entity);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_milestone.created",
                "learning_milestone",
                entity.getId(),
                Map.of("name", entity.getName())
        );

        return toResponse(entity, List.of(), Map.of());
    }

    @Transactional
    public LearningMilestoneResponse updateMilestone(
            UUID workspaceId,
            UUID milestoneId,
            UpdateMilestoneRequest request
    ) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningMilestoneEntity entity = requireMilestone(workspaceId, milestoneId);
        if (request.version() != null && !request.version().equals(entity.getVersion())) {
            throw new ConflictException("Milestone version conflict");
        }

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Milestone name must not be blank");
            }
            entity.setName(trimmed);
        }
        if (request.description() != null) {
            entity.setDescription(normalizeOptionalText(request.description()));
        }
        if (Boolean.TRUE.equals(request.clearTargetDate())) {
            entity.setTargetDate(null);
        } else if (request.targetDate() != null) {
            entity.setTargetDate(request.targetDate());
        }
        if (request.sort() != null) {
            entity.setSort(request.sort());
        }
        // Milestones require explicit human confirmation; never auto-completed by task status.
        if (request.completed() != null) {
            if (request.completed()) {
                if (entity.getCompletedAt() == null) {
                    entity.setCompletedAt(Instant.now());
                }
            } else {
                entity.setCompletedAt(null);
            }
        }

        int updated = milestoneMapper.updateById(entity);
        if (updated == 0) {
            throw new ConflictException("Milestone version conflict");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_milestone.updated",
                "learning_milestone",
                entity.getId(),
                Map.of("name", entity.getName(), "completed", entity.getCompletedAt() != null)
        );

        return loadSingleResponse(workspaceId, entity.getId());
    }

    @Transactional
    public void deleteMilestone(UUID workspaceId, UUID milestoneId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningMilestoneEntity entity = requireMilestone(workspaceId, milestoneId);
        milestoneMapper.deleteById(entity.getId());

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_milestone.deleted",
                "learning_milestone",
                entity.getId(),
                Map.of("name", entity.getName())
        );
    }

    @Transactional
    public LearningMilestoneResponse attachTasks(UUID workspaceId, UUID milestoneId, AttachTasksRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningMilestoneEntity milestone = requireMilestone(workspaceId, milestoneId);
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
            attachedCount += milestoneMapper.insertMilestoneTaskIgnoreConflict(workspaceId, milestone.getId(), taskId, now);
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_milestone.tasks_attached",
                "learning_milestone",
                milestone.getId(),
                Map.of("name", milestone.getName(), "attachedCount", attachedCount, "requestedCount", uniqueTaskIds.size())
        );

        return loadSingleResponse(workspaceId, milestone.getId());
    }

    @Transactional
    public void detachTask(UUID workspaceId, UUID milestoneId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        LearningMilestoneEntity milestone = requireMilestone(workspaceId, milestoneId);
        milestoneMapper.deleteMilestoneTask(workspaceId, milestone.getId(), taskId);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "learning_milestone.task_detached",
                "learning_milestone",
                milestone.getId(),
                Map.of("name", milestone.getName(), "taskId", taskId.toString())
        );
    }

    private LearningMilestoneResponse loadSingleResponse(UUID workspaceId, UUID milestoneId) {
        LearningMilestoneEntity entity = requireMilestone(workspaceId, milestoneId);
        List<UUID> taskIds = milestoneMapper.findTaskIdsByMilestoneId(workspaceId, milestoneId);
        Map<UUID, TaskPlanningSummary> taskMap = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, taskIds);
        return toResponse(entity, taskIds, taskMap);
    }

    private LearningMilestoneEntity requireMilestone(UUID workspaceId, UUID milestoneId) {
        LearningMilestoneEntity entity = milestoneMapper.findByIdAndWorkspace(milestoneId, workspaceId);
        if (entity == null) {
            throw new ResourceNotFoundException("Learning milestone not found in workspace");
        }
        return entity;
    }

    private static LearningMilestoneResponse toResponse(
            LearningMilestoneEntity milestone,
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
        return new LearningMilestoneResponse(
                milestone.getId(),
                milestone.getWorkspaceId(),
                milestone.getName(),
                milestone.getDescription(),
                milestone.getTargetDate(),
                milestone.getCompletedAt(),
                milestone.getCompletedAt() != null,
                milestone.getSort() != null ? milestone.getSort() : 0,
                tasks.size(),
                doneCount,
                tasks,
                milestone.getVersion() != null ? milestone.getVersion() : 0L,
                milestone.getCreatedAt(),
                milestone.getUpdatedAt()
        );
    }

    private static String normalizeOptionalText(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
