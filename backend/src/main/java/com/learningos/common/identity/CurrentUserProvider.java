package com.learningos.common.identity;

import com.learningos.common.web.UnauthorizedException;

import java.util.Optional;
import java.util.UUID;

/**
 * Provides the active user identity for the current request/execution context.
 * When a {@link RequestActor} is bound (e.g. an authenticated MCP AI Connection), its owner user takes precedence.
 */
public interface CurrentUserProvider {

    Optional<CurrentUser> getCurrentUser();

    default Optional<UUID> getCurrentSessionId() {
        return Optional.empty();
    }

    default CurrentUser requireCurrentUser() {
        return RequestActorContext.get()
                .map(RequestActor::user)
                .or(this::getCurrentUser)
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
