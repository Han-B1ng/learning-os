package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Request payload for adding a prerequisite blocker task (blockerTaskId blocks taskId)")
public record AddTaskDependencyRequest(
        @Schema(description = "Prerequisite blocker task ID in the same workspace")
        @NotNull(message = "blockerTaskId is required")
        UUID blockerTaskId
) {
}
