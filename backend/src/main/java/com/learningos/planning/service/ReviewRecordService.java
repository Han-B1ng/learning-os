package com.learningos.planning.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.planning.dto.CreateReviewRecordRequest;
import com.learningos.planning.entity.ReviewRecordEntity;
import com.learningos.planning.mapper.ReviewRecordMapper;
import com.learningos.planning.vo.ReviewRecordResponse;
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
import java.util.Objects;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ReviewRecordService {

    private static final Set<String> VALID_OUTCOMES = Set.of("solid", "fuzzy", "revisit");
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 100;

    private final ReviewRecordMapper reviewRecordMapper;
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final TaskPlanningAccessApi taskPlanningAccessApi;
    private final ActivityLogApi activityLogApi;

    public ReviewRecordService(
            ReviewRecordMapper reviewRecordMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            TaskPlanningAccessApi taskPlanningAccessApi,
            ActivityLogApi activityLogApi
    ) {
        this.reviewRecordMapper = reviewRecordMapper;
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.taskPlanningAccessApi = taskPlanningAccessApi;
        this.activityLogApi = activityLogApi;
    }

    public List<ReviewRecordResponse> listReviews(
            UUID workspaceId,
            UUID nodeId,
            UUID taskId,
            LocalDate dueBefore,
            Integer limit
    ) {
        int effectiveLimit = limit == null ? DEFAULT_LIMIT : Math.max(1, Math.min(MAX_LIMIT, limit));
        return findReviews(workspaceId, nodeId, taskId, dueBefore, effectiveLimit);
    }

    public List<ReviewRecordResponse> listTaskReviews(UUID workspaceId, UUID taskId) {
        return findReviews(workspaceId, null, Objects.requireNonNull(taskId), null, null);
    }

    private List<ReviewRecordResponse> findReviews(
            UUID workspaceId, UUID nodeId, UUID taskId, LocalDate dueBefore, Integer limit
    ) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceRead(workspaceId, user.id());

        List<ReviewRecordEntity> entities = reviewRecordMapper.findFiltered(
                workspaceId, nodeId, taskId, dueBefore, limit
        );
        if (entities.isEmpty()) {
            return List.of();
        }

        Set<UUID> nodeIds = new LinkedHashSet<>();
        Set<UUID> taskIds = new LinkedHashSet<>();
        for (ReviewRecordEntity e : entities) {
            if (e.getNodeId() != null) {
                nodeIds.add(e.getNodeId());
            }
            if (e.getTaskId() != null) {
                taskIds.add(e.getTaskId());
            }
        }

        Map<UUID, String> nodeNames = knowledgeNodeAccessApi.findActiveNodeNamesByIds(workspaceId, nodeIds);
        Map<UUID, TaskPlanningSummary> taskSummaries = taskPlanningAccessApi.findActiveTasksByIds(workspaceId, taskIds);

        List<ReviewRecordResponse> result = new ArrayList<>(entities.size());
        for (ReviewRecordEntity entity : entities) {
            String nodeName = entity.getNodeId() != null ? nodeNames.get(entity.getNodeId()) : null;
            TaskPlanningSummary task = entity.getTaskId() != null ? taskSummaries.get(entity.getTaskId()) : null;
            result.add(toResponse(entity, nodeName, task));
        }
        return result;
    }

    @Transactional
    public ReviewRecordResponse createReview(UUID workspaceId, CreateReviewRecordRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        boolean hasNode = request.nodeId() != null;
        boolean hasTask = request.taskId() != null;
        if (hasNode == hasTask) {
            throw new IllegalArgumentException("Provide exactly one of nodeId or taskId");
        }

        String outcome = normalizeOutcome(request.outcome());
        String nodeName = null;
        TaskPlanningSummary taskSummary = null;

        if (hasNode) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(request.nodeId(), workspaceId);
            nodeName = knowledgeNodeAccessApi.findActiveNodeNamesByIds(workspaceId, List.of(request.nodeId()))
                    .get(request.nodeId());
        } else {
            taskSummary = taskPlanningAccessApi.requireActiveTaskInWorkspace(request.taskId(), workspaceId);
        }

        ReviewRecordEntity entity = new ReviewRecordEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setReviewerUserId(user.id());
        entity.setReviewerDisplayName(user.displayName());
        entity.setNodeId(request.nodeId());
        entity.setTaskId(request.taskId());
        entity.setOutcome(outcome);
        entity.setNote(normalizeOptionalText(request.note()));
        entity.setNextReviewDate(request.nextReviewDate());
        entity.setReviewedAt(Instant.now());
        reviewRecordMapper.insert(entity);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("outcome", entity.getOutcome());
        if (entity.getNodeId() != null) {
            summary.put("nodeId", entity.getNodeId().toString());
        }
        if (entity.getTaskId() != null) {
            summary.put("taskId", entity.getTaskId().toString());
        }
        if (entity.getNextReviewDate() != null) {
            summary.put("nextReviewDate", entity.getNextReviewDate().toString());
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "review_record.created",
                "review_record",
                entity.getId(),
                summary
        );

        return toResponse(entity, nodeName, taskSummary);
    }

    @Transactional
    public void deleteReview(UUID workspaceId, UUID reviewId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        ReviewRecordEntity entity = reviewRecordMapper.findByIdAndWorkspace(reviewId, workspaceId);
        if (entity == null) {
            throw new ResourceNotFoundException("Review record not found in workspace");
        }

        reviewRecordMapper.deleteById(entity.getId());

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "review_record.deleted",
                "review_record",
                entity.getId(),
                Map.of("outcome", entity.getOutcome())
        );
    }

    private static ReviewRecordResponse toResponse(
            ReviewRecordEntity entity,
            String nodeName,
            TaskPlanningSummary task
    ) {
        return new ReviewRecordResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getNodeId(),
                nodeName,
                entity.getTaskId(),
                task != null ? task.title() : null,
                task != null ? task.issueKey() : null,
                entity.getOutcome(),
                entity.getNote(),
                entity.getNextReviewDate(),
                entity.getReviewedAt(),
                entity.getCreatedAt(),
                entity.getReviewerUserId(),
                entity.getReviewerDisplayName(),
                entity.getUpdatedAt()
        );
    }

    private static String normalizeOutcome(String raw) {
        if (raw == null || raw.isBlank()) {
            return "solid";
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!VALID_OUTCOMES.contains(normalized)) {
            throw new IllegalArgumentException("Invalid review outcome: " + raw + " (expected solid, fuzzy, or revisit)");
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
