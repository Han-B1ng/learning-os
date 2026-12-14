package com.learningos.common.event;

import java.util.UUID;

/**
 * Domain-neutral event published when authentication sessions are invalidated
 * (logout, single-device revoke, revoke-others, password change, replay fuse, or account disable).
 * Listeners such as SSE broadcasters immediately terminate matching streams after commit.
 */
public record AuthSessionInvalidatedEvent(
        UUID userId,
        UUID revokedSessionId,
        UUID keepSessionId
) {

    public static AuthSessionInvalidatedEvent singleSession(UUID userId, UUID sessionId) {
        return new AuthSessionInvalidatedEvent(userId, sessionId, null);
    }

    public static AuthSessionInvalidatedEvent allOtherSessions(UUID userId, UUID keepSessionId) {
        return new AuthSessionInvalidatedEvent(userId, null, keepSessionId);
    }

    public static AuthSessionInvalidatedEvent allUserSessions(UUID userId) {
        return new AuthSessionInvalidatedEvent(userId, null, null);
    }
}
