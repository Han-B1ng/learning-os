package com.learningos.identity.api;

import com.learningos.common.identity.CurrentUser;

import java.util.Optional;
import java.util.UUID;

/**
 * Public interface of the identity module for ensuring and looking up users in {@code users}.
 */
public interface UserIdentityApi {

    /**
     * Idempotently ensures a row exists in {@code users} for the given authenticated user.
     */
    void ensureUserExists(CurrentUser currentUser);

    /**
     * Loads a user by ID regardless of status.
     */
    Optional<CurrentUser> findById(UUID userId);

    /**
     * Loads an active user by ID for reconstructing owner context during AI Connection authentication.
     * Disabled users return empty so their MCP tokens are immediately rejected.
     */
    Optional<CurrentUser> findActiveById(UUID userId);
}
