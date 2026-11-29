package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for creating a reference link between two knowledge nodes in the same workspace")
public record CreateKnowledgeLinkRequest(
        @Schema(description = "Source knowledge node ID")
        @NotNull(message = "sourceNodeId is required")
        UUID sourceNodeId,

        @Schema(description = "Target knowledge node ID (must differ from sourceNodeId and belong to same workspace)")
        @NotNull(message = "targetNodeId is required")
        UUID targetNodeId
) {
}
