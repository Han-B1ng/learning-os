package com.learningos.planning.vo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record LearningMilestoneResponse(
        UUID id,
        UUID workspaceId,
        String name,
        String description,
        LocalDate targetDate,
        Instant completedAt,
        boolean completed,
        int sort,
        int totalTaskCount,
        int doneTaskCount,
        List<PlanningTaskSummaryResponse> tasks,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
}
