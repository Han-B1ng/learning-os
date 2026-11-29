package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

@Schema(description = "Request payload for creating a custom saved view")
public record CreateSavedViewRequest(
        @Schema(description = "View name", example = "Urgent & High Priority")
        @NotBlank(message = "name must not be blank")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "Optional icon identifier")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Filter configuration JSON object")
        Map<String, Object> filterConfig,

        @Schema(description = "Display/grouping configuration JSON object")
        Map<String, Object> displayConfig,

        @Schema(description = "Optional sort order")
        Integer sort
) {
}
