package com.learningos.task.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Lightweight read-only task projection exposed across module boundaries for planning aggregation.
 */
public record TaskPlanningSummary(
        UUID id,
        String issueKey,
        String title,
        UUID nodeId,
        String nodeName,
        String statusCategory,
        String statusName,
        String priority,
        LocalDate startDate,
        LocalDate dueDate,
        Instant completedAt,
        Instant deletedAt
) {

    public boolean isDone() {
        return "done".equals(statusCategory);
    }

    public boolean isCanceled() {
        return "canceled".equals(statusCategory);
    }
}
