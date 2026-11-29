package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A knowledge node currently in Trash")
public record TrashedNodeItem(
        UUID id,
        String name,
        @Schema(nullable = true)
        UUID parentId,
        @Schema(description = "True if parentId is null or the original parent node is active; false if original parent is also in Trash")
        boolean parentActive,
        Instant deletedAt,
        long version
) {
}
