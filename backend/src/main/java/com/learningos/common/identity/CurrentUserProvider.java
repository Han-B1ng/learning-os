package com.learningos.common.identity;

import com.learningos.common.web.UnauthorizedException;

import java.util.Optional;

/**
 * Provides the active user identity for the current request/execution context.
 */
public interface CurrentUserProvider {

    Optional<CurrentUser> getCurrentUser();

    default CurrentUser requireCurrentUser() {
        return getCurrentUser()
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
