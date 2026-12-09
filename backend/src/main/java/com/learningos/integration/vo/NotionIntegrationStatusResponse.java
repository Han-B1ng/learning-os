package com.learningos.integration.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Notion integration connection status for a workspace (never exposes plaintext credentials)")
public record NotionIntegrationStatusResponse(
        boolean encryptionAvailable,
        boolean connected,
        String authMode,
        String maskedHint,
        String externalWorkspaceName,
        String defaultParentPageId,
        Instant updatedAt
) {
}
