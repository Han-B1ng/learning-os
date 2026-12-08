package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Knowledge graph node with subtree-aggregated authoritative task statistics")
public record GraphNodeResponse(
        UUID id,
        UUID parentId,
        String name,
        String icon,
        Integer sort,
        boolean isFavorite,
        @Schema(nullable = true)
        Double pinnedX,
        @Schema(nullable = true)
        Double pinnedY,
        @Schema(nullable = true)
        Instant archivedAt,
        long effectiveTaskCount,
        long doneCount,
        long inProgressCount,
        long reviewCount,
        long backlogCount,
        long todoCount,
        @Schema(description = "doneCount / effectiveTaskCount, or null when effectiveTaskCount == 0", nullable = true)
        Double completionRate,
        @Schema(description = "Default execution status color key by DEC-012/DEC-030 priority", allowableValues = {"blue", "yellow", "green", "purple", "gray"})
        String defaultColorKey
) {
}
