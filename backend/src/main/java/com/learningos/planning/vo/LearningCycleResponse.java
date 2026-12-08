package com.learningos.planning.vo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record LearningCycleResponse(
        UUID id,
        UUID workspaceId,
        String name,
        String goal,
        LocalDate startDate,
        LocalDate endDate,
        String status,
        int totalTaskCount,
        int doneTaskCount,
        List<PlanningTaskSummaryResponse> tasks,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
}
