package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Task representation")
public record TaskResponse(
        UUID id,
        UUID workspaceId,
        UUID nodeId,
        UUID parentTaskId,
        String title,
        String description,
        UUID statusId,
        Integer sort,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
