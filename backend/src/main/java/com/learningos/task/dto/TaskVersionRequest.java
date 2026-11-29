package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Optimistic lock version payload for task lifecycle transitions (archive, unarchive, trash)")
public record TaskVersionRequest(
        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
}
