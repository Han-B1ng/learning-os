package com.learningos.workflow.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Definition of one workflow status when creating a node-scoped workflow override")
public record WorkflowStatusSeedItem(
        @Schema(description = "Display name", example = "待精读")
        @NotBlank(message = "name must not be blank")
        @Size(max = 80, message = "name must not exceed 80 characters")
        String name,

        @Schema(description = "Hex color string", example = "#3b82f6")
        @NotBlank(message = "color must not be blank")
        @Size(max = 32, message = "color must not exceed 32 characters")
        String color,

        @Schema(description = "Fixed status category (backlog, todo, in_progress, review, done, canceled)")
        @NotBlank(message = "category must not be blank")
        String category,

        @Schema(description = "Optional sort order", example = "0")
        Integer sort,

        @Schema(description = "Whether this status is the default for the node scope")
        Boolean isDefault
) {
}
