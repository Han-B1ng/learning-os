package com.learningos.planning.vo;

import com.learningos.task.api.TaskPlanningSummary;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PlanningTaskSummaryResponse(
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
        Instant completedAt
) {

    public static PlanningTaskSummaryResponse fromSummary(TaskPlanningSummary summary) {
        return new PlanningTaskSummaryResponse(
                summary.id(),
                summary.issueKey(),
                summary.title(),
                summary.nodeId(),
                summary.nodeName(),
                summary.statusCategory(),
                summary.statusName(),
                summary.priority(),
                summary.startDate(),
                summary.dueDate(),
                summary.completedAt()
        );
    }
}
