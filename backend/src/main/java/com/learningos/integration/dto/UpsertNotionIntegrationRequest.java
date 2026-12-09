package com.learningos.integration.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload for connecting or updating a workspace Notion integration")
public record UpsertNotionIntegrationRequest(
        @Schema(description = "Notion internal integration token (encrypted at rest, never returned)")
        @NotBlank(message = "token must not be blank")
        @Size(max = 512, message = "token must not exceed 512 characters")
        String token,

        @Schema(description = "Optional display name of the external Notion workspace")
        @Size(max = 200, message = "externalWorkspaceName must not exceed 200 characters")
        String externalWorkspaceName,

        @Schema(description = "Optional default parent Notion page ID or URL for task archiving")
        @Size(max = 512, message = "defaultParentPageId must not exceed 512 characters")
        String defaultParentPageId,

        @Schema(description = "Whether to verify connectivity against Notion API before saving (default true)")
        Boolean verifyConnection
) {
}
