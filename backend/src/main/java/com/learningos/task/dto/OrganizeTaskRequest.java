package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for organizing task placement: assigning an Inbox task to a node, moving a parent task across nodes (cascading subtasks), or updating parentTaskId")
public record OrganizeTaskRequest(
        @Schema(description = "Target knowledge node ID; null returns a standalone task to Inbox (forbidden if task has subtasks or parentTaskId is set)")
        UUID nodeId,

        @Schema(description = "Target parent task ID (null makes/keeps top-level; non-null requires single-level subtask in the same node)")
        UUID parentTaskId,

        @Schema(description = "Optional workflow status ID to set atomically while organizing")
        UUID statusId,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
}
