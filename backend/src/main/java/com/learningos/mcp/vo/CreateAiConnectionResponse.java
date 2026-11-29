package com.learningos.mcp.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Response returned once when creating an AI Connection; plainTextToken is never shown again")
public record CreateAiConnectionResponse(
        AiConnectionResponse connection,
        @Schema(description = "One-time plaintext Bearer token (los_mcp_...). Store securely; cannot be retrieved later.")
        String plainTextToken
) {
}
