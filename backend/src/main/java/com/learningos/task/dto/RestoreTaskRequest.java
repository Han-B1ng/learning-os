package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for restoring a task from trash")
public record RestoreTaskRequest(
        @Schema(description = "Optional new active knowledge node ID when the original node is still in trash")
        UUID targetNodeId,

        @Schema(description = "Expected optimistic lock version", example = "1")
        @NotNull(message = "version is required")
        Long version
) {
}
