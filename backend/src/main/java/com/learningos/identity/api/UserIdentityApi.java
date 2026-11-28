package com.learningos.identity.api;

import com.learningos.common.identity.CurrentUser;

/**
 * Public interface of the identity module for ensuring authenticated users exist in {@code users}.
 */
public interface UserIdentityApi {

    /**
     * Idempotently ensures a row exists in {@code users} for the given authenticated user.
     */
    void ensureUserExists(CurrentUser currentUser);
}
