package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Request payload for updating task metadata, dates, priority, snooze, or status with optimistic locking")
public record UpdateTaskRequest(
        @Schema(description = "Updated task title (optional; if provided, must not be blank)")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Schema(description = "Updated task description (optional)")
        String description,

        @Schema(description = "Updated workflow status ID in the same workspace (optional)")
        UUID statusId,

        @Schema(description = "Updated priority (urgent, high, medium, low, none)", allowableValues = {"urgent", "high", "medium", "low", "none"})
        String priority,

        @Schema(description = "Updated planned start date (YYYY-MM-DD)")
        LocalDate startDate,

        @Schema(description = "Updated due date (YYYY-MM-DD)")
        LocalDate dueDate,

        @Schema(description = "Updated snooze-until timestamp (UTC)")
        Instant snoozedUntil,

        @Schema(description = "Set true to explicitly clear snoozedUntil")
        Boolean clearSnooze,

        @Schema(description = "Updated sort order (optional)")
        Integer sort,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version,
        UUID assigneeUserId,
        Boolean clearAssignee
) {
    public UpdateTaskRequest(String title, String description, UUID statusId, String priority,
                             LocalDate startDate, LocalDate dueDate, Instant snoozedUntil, Boolean clearSnooze,
                             Integer sort, Long version) {
        this(title, description, statusId, priority, startDate, dueDate, snoozedUntil, clearSnooze, sort, version, null, null);
    }

    public UpdateTaskRequest(String title, String description, UUID statusId, Integer sort, Long version) {
        this(title, description, statusId, null, null, null, null, null, sort, version);
    }
}
