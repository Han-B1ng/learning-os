package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for updating task title, description, status, or sort order with optimistic locking")
public record UpdateTaskRequest(
        @Schema(description = "Updated task title (optional; if provided, must not be blank)")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Schema(description = "Updated task description (optional)")
        String description,

        @Schema(description = "Updated workflow status ID in the same workspace (optional)")
        UUID statusId,

        @Schema(description = "Updated sort order (optional)")
        Integer sort,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
}
