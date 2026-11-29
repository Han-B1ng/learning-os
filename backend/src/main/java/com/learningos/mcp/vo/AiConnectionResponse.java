package com.learningos.mcp.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "AI Connection metadata (never exposes plaintext token or SHA-256 hash)")
public record AiConnectionResponse(
        UUID id,
        String name,
        String provider,
        String tokenPrefix,
        List<String> permissions,
        List<UUID> workspaceIds,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant revokedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
