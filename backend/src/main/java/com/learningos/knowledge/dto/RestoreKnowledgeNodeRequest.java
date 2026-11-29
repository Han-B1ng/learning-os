package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for restoring a trashed knowledge node subtree")
public record RestoreKnowledgeNodeRequest(
        @Schema(description = "Optional new active parent node ID when the original parent is still in Trash")
        UUID parentId,

        @Schema(description = "Set true to explicitly restore the node to top-level (parentId = null) when the original parent is in Trash")
        Boolean moveToRoot,

        @Schema(description = "Expected optimistic lock version", example = "1")
        @NotNull(message = "version is required")
        Long version
) {
}
