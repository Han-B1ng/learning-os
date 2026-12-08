package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Recursive knowledge tree node representation")
public record KnowledgeTreeNodeResponse(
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
        Instant updatedAt,
        List<KnowledgeTreeNodeResponse> children
) {
}
