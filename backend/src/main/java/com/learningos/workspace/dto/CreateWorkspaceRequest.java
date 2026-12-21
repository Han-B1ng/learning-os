package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for creating a workspace")
public record CreateWorkspaceRequest(
        @Schema(description = "Workspace display name", example = "Computer Science")
        @NotBlank(message = "name must not be blank")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "Optional workspace icon identifier", example = "book")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Optional task identifier prefix (2-12 uppercase alphanumeric chars, defaults to LOS)", example = "CS")
        @Size(max = 12, message = "issuePrefix must not exceed 12 characters")
        String issuePrefix, UUID teamId, UUID groupId
) {
    public CreateWorkspaceRequest(String name, String icon) {
        this(name, icon, null, null, null);
    }
}
