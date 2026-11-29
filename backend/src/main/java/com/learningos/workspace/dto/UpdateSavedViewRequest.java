package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.util.Map;

@Schema(description = "Request payload for updating a custom saved view")
public record UpdateSavedViewRequest(
        @Schema(description = "Updated view name (optional; if provided, must not be blank)")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "Updated icon identifier (optional)")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Updated filter configuration (optional)")
        Map<String, Object> filterConfig,

        @Schema(description = "Updated display configuration (optional)")
        Map<String, Object> displayConfig,

        @Schema(description = "Updated sort order (optional)")
        Integer sort
) {
}
