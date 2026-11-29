package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for creating an assigned task, subtask, or Inbox task")
public record CreateTaskRequest(
        @Schema(description = "Target knowledge node ID; null means Inbox unless parentTaskId is provided (in which case nodeId is inherited from parent)")
        UUID nodeId,

        @Schema(description = "Optional parent task ID (must be a top-level assigned task in the same workspace; single-level subtasks only)")
        UUID parentTaskId,

        @Schema(description = "Task title", example = "Implement page table walker")
        @NotBlank(message = "title must not be blank")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Schema(description = "Optional Markdown description")
        String description,

        @Schema(description = "Optional workflow status ID in this workspace. When omitted: assigned tasks default to the workspace's first 'todo' status; Inbox tasks default to the workspace's default 'backlog' status.")
        UUID statusId,

        @Schema(description = "Optional sort order (defaults to 0)", example = "0")
        Integer sort
) {
}
