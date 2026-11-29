package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for attaching a secondary knowledge node link to a task")
public record LinkTaskNodeRequest(
        @Schema(description = "Target knowledge node ID in the same workspace (must differ from the task's primary nodeId)")
        @NotNull(message = "nodeId is required")
        UUID nodeId
) {
}
