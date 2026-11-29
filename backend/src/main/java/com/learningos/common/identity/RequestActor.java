package com.learningos.common.identity;

import java.util.Set;
import java.util.UUID;

/**
 * Request-scoped actor context distinguishing regular REST user calls from AI Connection MCP calls.
 */
public record RequestActor(
        CurrentUser user,
        String actorType,
        String source,
        UUID aiConnectionId,
        Set<UUID> allowedWorkspaceIds,
        Set<String> permissions
) {
    public static RequestActor forAiConnection(
            CurrentUser ownerUser,
            UUID aiConnectionId,
            Set<UUID> allowedWorkspaceIds,
            Set<String> permissions
    ) {
        return new RequestActor(
                ownerUser,
                "ai",
                "mcp",
                aiConnectionId,
                Set.copyOf(allowedWorkspaceIds),
                Set.copyOf(permissions)
        );
    }

    public boolean isAiConnection() {
        return "ai".equals(actorType) && aiConnectionId != null;
    }

    public boolean isWorkspaceAllowed(UUID workspaceId) {
        return !isAiConnection() || (allowedWorkspaceIds != null && allowedWorkspaceIds.contains(workspaceId));
    }

    public boolean hasPermission(String permission) {
        return !isAiConnection() || (permissions != null && permissions.contains(permission));
    }
}
