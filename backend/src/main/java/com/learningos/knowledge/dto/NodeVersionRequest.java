package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Optimistic lock version payload for moving a knowledge node subtree to Trash")
public record NodeVersionRequest(
        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
}
