package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Inbox task representation (nodeId and parentTaskId are always null)")
public record InboxTaskResponse(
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
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
