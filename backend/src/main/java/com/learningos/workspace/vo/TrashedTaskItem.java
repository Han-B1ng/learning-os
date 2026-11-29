package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "A task currently in Trash")
public record TrashedTaskItem(
        UUID id,
        String taskKey,
        String title,
        @Schema(nullable = true)
        UUID primaryNodeId,
        @Schema(nullable = true)
        String primaryNodeName,
        @Schema(description = "True if Inbox task (primaryNodeId is null) or its original primary node is active; false if primary node is also in Trash")
        boolean primaryNodeActive,
        Instant deletedAt,
        long version
) {
}
