package com.learningos.planning.vo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PlanningReviewSummaryResponse(
        int dueTodayCount,
        int overdueCount,
        int reviewedLast7Days,
        int reviewedLast30Days,
        MasteryBreakdown masteryBreakdown,
        List<DueReviewItem> dueQueue,
        CycleDigest cycleDigest
) {
    public record MasteryBreakdown(
            int solidCount,
            int fuzzyCount,
            int revisitCount,
            int totalCount
    ) {
    }

    public record DueReviewItem(
            UUID latestReviewId,
            String targetType,
            UUID taskId,
            String taskTitle,
            String taskIssueKey,
            UUID nodeId,
            String nodeName,
            String lastOutcome,
            String lastNote,
            LocalDate nextReviewDate,
            boolean overdue,
            int solidStreak,
            int recommendedNextDays,
            Instant reviewedAt
    ) {
    }

    public record RecentCompletedCycle(
            UUID id,
            String name,
            LocalDate startDate,
            LocalDate endDate
    ) {
    }

    public record CycleDigest(
            int totalCycles,
            int completedCycles,
            int activeCycles,
            int totalMilestones,
            int completedMilestones,
            List<RecentCompletedCycle> recentCompletedCycles
    ) {
    }
}
