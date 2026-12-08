package com.learningos.common.event;

import com.learningos.common.identity.RequestActor;
import com.learningos.common.identity.RequestActorContext;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain-neutral event published when workspace data changes inside a transaction.
 * Broadcast to SSE subscribers only after the publishing transaction commits.
 */
public record WorkspaceChangedEvent(
        UUID workspaceId,
        String entityType,
        UUID entityId,
        String action,
        String source,
        Instant occurredAt
) {

    public static WorkspaceChangedEvent fromCurrentActor(
            UUID workspaceId,
            String entityType,
            UUID entityId,
            String action
    ) {
        RequestActor actor = RequestActorContext.get().orElse(null);
        String source = (actor != null && actor.isAiConnection() && actor.source() != null)
                ? actor.source()
                : "rest";
        return new WorkspaceChangedEvent(workspaceId, entityType, entityId, action, source, Instant.now());
    }
}
