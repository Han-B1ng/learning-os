package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Task representation with workspace-scoped identifier, priority, dates, snooze, and blocker flag")
public record TaskResponse(
        UUID id,
        UUID workspaceId,
        long taskNumber,
        String identifier,
        UUID nodeId,
        String nodeName,
        UUID parentTaskId,
        String title,
        String description,
        UUID statusId,
        String priority,
        LocalDate startDate,
        LocalDate dueDate,
        Instant snoozedUntil,
        boolean isBlocked,
        Integer sort,
        Instant archivedAt,
        Instant deletedAt,
        Long version,
        Instant createdAt,
        UUID assigneeUserId,
        String assigneeDisplayName,
        Instant updatedAt
) {
}
