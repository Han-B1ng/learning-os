package com.learningos.planning.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.planning.dto.CreateReviewRecordRequest;
import com.learningos.planning.entity.LearningCycleEntity;
import com.learningos.planning.entity.LearningMilestoneEntity;
import com.learningos.planning.entity.ReviewRecordEntity;
import com.learningos.planning.mapper.LearningCycleMapper;
import com.learningos.planning.mapper.LearningMilestoneMapper;
import com.learningos.planning.mapper.ReviewRecordMapper;
import com.learningos.planning.vo.PlanningReviewSummaryResponse;
import com.learningos.planning.vo.ReviewRecordResponse;
import com.learningos.task.api.TaskPlanningAccessApi;
import com.learningos.task.api.TaskPlanningSummary;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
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
    private static final int DUE_QUEUE_LIMIT = 20;
    private static final int RECENT_COMPLETED_CYCLES_LIMIT = 5;

    private final ReviewRecordMapper reviewRecordMapper;
    private final LearningCycleMapper learningCycleMapper;
    private final LearningMilestoneMapper learningMilestoneMapper;
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final TaskPlanningAccessApi taskPlanningAccessApi;
    private final ActivityLogApi activityLogApi;

    public ReviewRecordService(
            ReviewRecordMapper reviewRecordMapper,
            LearningCycleMapper learningCycleMapper,
            LearningMilestoneMapper learningMilestoneMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            TaskPlanningAccessApi taskPlanningAccessApi,
            ActivityLogApi activityLogApi
    ) {
        this.reviewRecordMapper = reviewRecordMapper;
        this.learningCycleMapper = learningCycleMapper;
        this.learningMilestoneMapper = learningMilestoneMapper;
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

        LocalDate effectiveNextReviewDate = request.nextReviewDate();
        if (effectiveNextReviewDate == null) {
            List<String> recentOutcomes = reviewRecordMapper.findRecentOutcomesForTarget(
                    workspaceId,
                    request.nodeId(),
                    request.taskId()
            );
            int priorSolidStreak = countLeadingSolidStreak(recentOutcomes);
            int recommendedDays = recommendedDaysForOutcome(outcome, priorSolidStreak);
            effectiveNextReviewDate = LocalDate.now().plusDays(recommendedDays);
        }

        ReviewRecordEntity entity = new ReviewRecordEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setReviewerUserId(user.id());
        entity.setReviewerDisplayName(user.displayName());
        entity.setNodeId(request.nodeId());
        entity.setTaskId(request.taskId());
        entity.setOutcome(outcome);
        entity.setNote(normalizeOptionalText(request.note()));
        entity.setNextReviewDate(effectiveNextReviewDate);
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

    public PlanningReviewSummaryResponse getReviewSummary(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceRead(workspaceId, user.id());

        Instant now = Instant.now();
        LocalDate today = LocalDate.now();
        Instant cutoff7d = now.minus(7, ChronoUnit.DAYS);
        Instant cutoff30d = now.minus(30, ChronoUnit.DAYS);

        List<ReviewRecordEntity> allReviews = reviewRecordMapper.findAllByWorkspaceOrdered(workspaceId);

        int reviewedLast7Days = 0;
        int reviewedLast30Days = 0;
        Map<String, List<ReviewRecordEntity>> byTarget = new LinkedHashMap<>();
        Set<UUID> nodeIds = new LinkedHashSet<>();
        Set<UUID> taskIds = new LinkedHashSet<>();

        for (ReviewRecordEntity review : allReviews) {
            Instant reviewedAt = review.getReviewedAt() != null ? review.getReviewedAt() : review.getCreatedAt();
            if (reviewedAt != null) {
                if (!reviewedAt.isBefore(cutoff7d)) {
                    reviewedLast7Days++;
                }
                if (!reviewedAt.isBefore(cutoff30d)) {
                    reviewedLast30Days++;
                }
            }
            String targetKey = targetKeyOf(review);
            if (targetKey == null) {
                continue;
            }
            byTarget.computeIfAbsent(targetKey, k -> new ArrayList<>()).add(review);
            if (review.getNodeId() != null) {
                nodeIds.add(review.getNodeId());
            }
            if (review.getTaskId() != null) {
                taskIds.add(review.getTaskId());
            }
        }

        Map<UUID, String> nodeNames = nodeIds.isEmpty()
                ? Map.of()
                : knowledgeNodeAccessApi.findActiveNodeNamesByIds(workspaceId, nodeIds);
        Map<UUID, TaskPlanningSummary> taskSummaries = taskIds.isEmpty()
                ? Map.of()
                : taskPlanningAccessApi.findActiveTasksByIds(workspaceId, taskIds);

        int solidCount = 0;
        int fuzzyCount = 0;
        int revisitCount = 0;
        int dueTodayCount = 0;
        int overdueCount = 0;
        List<PlanningReviewSummaryResponse.DueReviewItem> dueCandidates = new ArrayList<>();

        for (List<ReviewRecordEntity> targetReviews : byTarget.values()) {
            ReviewRecordEntity latest = targetReviews.get(0);
            boolean isTask = latest.getTaskId() != null;
            TaskPlanningSummary taskSummary = isTask ? taskSummaries.get(latest.getTaskId()) : null;
            String nodeName = !isTask && latest.getNodeId() != null ? nodeNames.get(latest.getNodeId()) : null;
            if ((isTask && taskSummary == null) || (!isTask && nodeName == null)) {
                continue;
            }

            switch (normalizeOutcome(latest.getOutcome())) {
                case "solid" -> solidCount++;
                case "fuzzy" -> fuzzyCount++;
                case "revisit" -> revisitCount++;
                default -> {
                }
            }

            LocalDate nextDate = latest.getNextReviewDate();
            if (nextDate != null && !nextDate.isAfter(today)) {
                boolean overdue = nextDate.isBefore(today);
                if (overdue) {
                    overdueCount++;
                } else {
                    dueTodayCount++;
                }
                List<String> outcomes = targetReviews.stream()
                        .map(ReviewRecordEntity::getOutcome)
                        .toList();
                int solidStreak = countLeadingSolidStreak(outcomes);
                int recommendedNextDays = recommendedDaysForOutcome("solid", solidStreak);
                dueCandidates.add(new PlanningReviewSummaryResponse.DueReviewItem(
                        latest.getId(),
                        isTask ? "task" : "node",
                        latest.getTaskId(),
                        taskSummary != null ? taskSummary.title() : null,
                        taskSummary != null ? taskSummary.issueKey() : null,
                        latest.getNodeId(),
                        nodeName,
                        latest.getOutcome(),
                        latest.getNote(),
                        nextDate,
                        overdue,
                        solidStreak,
                        recommendedNextDays,
                        latest.getReviewedAt()
                ));
            }
        }

        dueCandidates.sort(Comparator
                .comparing(PlanningReviewSummaryResponse.DueReviewItem::nextReviewDate)
                .thenComparing(
                        PlanningReviewSummaryResponse.DueReviewItem::reviewedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ));
        List<PlanningReviewSummaryResponse.DueReviewItem> dueQueue = dueCandidates.size() > DUE_QUEUE_LIMIT
                ? List.copyOf(dueCandidates.subList(0, DUE_QUEUE_LIMIT))
                : List.copyOf(dueCandidates);

        List<LearningCycleEntity> cycles = learningCycleMapper.findByWorkspaceOrdered(workspaceId);
        int completedCycles = 0;
        int activeCycles = 0;
        List<LearningCycleEntity> completedCycleEntities = new ArrayList<>();
        for (LearningCycleEntity cycle : cycles) {
            if ("completed".equals(cycle.getStatus())) {
                completedCycles++;
                completedCycleEntities.add(cycle);
            } else if ("active".equals(cycle.getStatus())) {
                activeCycles++;
            }
        }
        completedCycleEntities.sort(Comparator
                .comparing(LearningCycleEntity::getEndDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(LearningCycleEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        List<PlanningReviewSummaryResponse.RecentCompletedCycle> recentCompletedCycles = completedCycleEntities.stream()
                .limit(RECENT_COMPLETED_CYCLES_LIMIT)
                .map(c -> new PlanningReviewSummaryResponse.RecentCompletedCycle(
                        c.getId(),
                        c.getName(),
                        c.getStartDate(),
                        c.getEndDate()
                ))
                .toList();

        List<LearningMilestoneEntity> milestones = learningMilestoneMapper.findByWorkspaceOrdered(workspaceId);
        int completedMilestones = (int) milestones.stream()
                .filter(m -> m.getCompletedAt() != null)
                .count();

        PlanningReviewSummaryResponse.MasteryBreakdown masteryBreakdown =
                new PlanningReviewSummaryResponse.MasteryBreakdown(
                        solidCount,
                        fuzzyCount,
                        revisitCount,
                        solidCount + fuzzyCount + revisitCount
                );
        PlanningReviewSummaryResponse.CycleDigest cycleDigest =
                new PlanningReviewSummaryResponse.CycleDigest(
                        cycles.size(),
                        completedCycles,
                        activeCycles,
                        milestones.size(),
                        completedMilestones,
                        recentCompletedCycles
                );

        return new PlanningReviewSummaryResponse(
                dueTodayCount,
                overdueCount,
                reviewedLast7Days,
                reviewedLast30Days,
                masteryBreakdown,
                dueQueue,
                cycleDigest
        );
    }

    static int countLeadingSolidStreak(List<String> outcomesNewestFirst) {
        int streak = 0;
        if (outcomesNewestFirst == null) {
            return 0;
        }
        for (String raw : outcomesNewestFirst) {
            if (raw != null && "solid".equalsIgnoreCase(raw.trim())) {
                streak++;
            } else {
                break;
            }
        }
        return streak;
    }

    static int recommendedDaysForOutcome(String outcome, int priorSolidStreak) {
        return switch (outcome) {
            case "revisit" -> 1;
            case "fuzzy" -> 3;
            case "solid" -> {
                if (priorSolidStreak <= 0) {
                    yield 7;
                }
                if (priorSolidStreak == 1) {
                    yield 14;
                }
                yield 30;
            }
            default -> 7;
        };
    }

    private static String targetKeyOf(ReviewRecordEntity entity) {
        if (entity.getTaskId() != null) {
            return "task:" + entity.getTaskId();
        }
        if (entity.getNodeId() != null) {
            return "node:" + entity.getNodeId();
        }
        return null;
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
