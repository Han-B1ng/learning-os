package com.learningos.mcp.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Schema(description = "Request payload for creating an independent AI Connection")
public record CreateAiConnectionRequest(
        @Schema(description = "Human-readable connection name", example = "ChatGPT Study Assistant")
        @NotBlank(message = "name must not be blank")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "External AI provider identifier", example = "chatgpt")
        @NotBlank(message = "provider must not be blank")
        @Size(max = 64, message = "provider must not exceed 64 characters")
        String provider,

        @Schema(description = "Non-empty set of active workspace IDs owned by the current user to authorize")
        @NotEmpty(message = "workspaceIds must not be empty")
        Set<UUID> workspaceIds,

        @Schema(description = "Non-empty set of granted permissions (allowed: read, capture, write, organize)", example = "[\"read\", \"capture\"]")
        @NotEmpty(message = "permissions must not be empty")
        Set<String> permissions,

        @Schema(description = "Optional token expiration timestamp (UTC)")
        Instant expiresAt
) {
}
