package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for updating a workspace")
public record UpdateWorkspaceRequest(
        @Schema(description = "Updated workspace name (optional; if provided, must not be blank)", example = "Systems & CS")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "Updated workspace icon (optional)", example = "cpu")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version, UUID teamId, UUID groupId, Boolean clearGroup
) {
}
