package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for moving a knowledge node subtree to a new parent or top level")
public record MoveKnowledgeNodeRequest(
        @Schema(description = "Target parent node ID in the same workspace; null moves the node to top level")
        UUID parentId,

        @Schema(description = "Optional new sibling sort order (retains current sort if omitted)", example = "0")
        Integer sort,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
}
