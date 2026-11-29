package com.learningos.activity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Activity log entry")
public record ActivityLogResponse(
        UUID id,
        UUID workspaceId,
        UUID actorUserId,
        String actorType,
        String source,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> summary,
        Instant createdAt
) {
}
