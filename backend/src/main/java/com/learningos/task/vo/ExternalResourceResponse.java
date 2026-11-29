package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "External learning resource link")
public record ExternalResourceResponse(
        UUID id,
        UUID workspaceId,
        UUID nodeId,
        UUID taskId,
        String title,
        String url,
        String resourceType,
        int sort,
        Instant createdAt,
        Instant updatedAt
) {
}
