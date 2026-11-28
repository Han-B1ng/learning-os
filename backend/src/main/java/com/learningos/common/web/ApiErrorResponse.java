package com.learningos.common.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Minimal unified error response contract for REST APIs.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String code,
        String message,
        Instant timestamp,
        String path,
        Map<String, Object> details
) {
    public static ApiErrorResponse of(String code, String message, String path) {
        return new ApiErrorResponse(code, message, Instant.now(), path, null);
    }

    public static ApiErrorResponse of(String code, String message, String path, Map<String, Object> details) {
        return new ApiErrorResponse(code, message, Instant.now(), path, details);
    }
}
