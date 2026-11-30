package com.learningos.activity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Markdown learning progress comment")
public record CreateCommentRequest(
        @Schema(description = "Markdown comment body")
        @NotBlank(message = "body must not be blank")
        @Size(max = CreateCommentRequest.MAX_BODY_LENGTH, message = "body must not exceed 20000 characters")
        String body
) {
    public static final int MAX_BODY_LENGTH = 20_000;

    public static String normalizeBody(String body) {
        if (body == null || body.isBlank()) {
            throw new IllegalArgumentException("body must not be blank");
        }
        if (body.length() > MAX_BODY_LENGTH) {
            throw new IllegalArgumentException("body must not exceed 20000 characters");
        }
        return body.strip();
    }
}
