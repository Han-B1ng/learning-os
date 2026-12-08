package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Flat knowledge node representation")
public record KnowledgeNodeResponse(
        UUID id,
        UUID workspaceId,
        UUID parentId,
        String name,
        String description,
        String icon,
        Integer sort,
        boolean isFavorite,
        Double pinnedX,
        Double pinnedY,
        @Schema(nullable = true)
        Instant archivedAt,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
