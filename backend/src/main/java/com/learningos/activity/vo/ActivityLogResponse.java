package com.learningos.activity.vo;

import com.learningos.activity.entity.ActivityLogEntity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Schema(description = "Activity log entry")
public record ActivityLogResponse(
        UUID id,
        UUID workspaceId,
        UUID actorUserId,
        @Schema(description = "AI connection ID when performed via MCP; null for regular user REST actions", nullable = true)
        UUID aiConnectionId,
        String actorType,
        String source,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> summary,
        Instant createdAt
) {
    public static ActivityLogResponse fromEntity(ActivityLogEntity entity) {
        return new ActivityLogResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getActorUserId(),
                entity.getAiConnectionId(),
                entity.getActorType(),
                entity.getSource(),
                entity.getAction(),
                entity.getEntityType(),
                entity.getEntityId(),
                entity.getSummary(),
                entity.getCreatedAt()
        );
    }
}
