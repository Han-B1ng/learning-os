package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Saved custom view representation")
public record SavedViewResponse(
        UUID id,
        UUID workspaceId,
        String name,
        String icon,
        Map<String, Object> filterConfig,
        Map<String, Object> displayConfig,
        int sort,
        Instant createdAt,
        Instant updatedAt
) {
}
