package com.learningos.workflow.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload to update a workflow status's name, color, or sort (category is immutable)")
public record UpdateWorkflowStatusRequest(
        @Schema(description = "Updated display name", example = "精读中")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name,

        @Schema(description = "Updated hex color", example = "#2563eb")
        @Size(max = 32, message = "color must not exceed 32 characters")
        String color,

        @Schema(description = "Updated sort order", example = "2")
        Integer sort
) {
}
