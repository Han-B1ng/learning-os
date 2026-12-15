package com.learningos.identity.api;

import com.learningos.common.identity.CurrentUser;

import java.util.UUID;

/**
 * Public read-only interface of the identity module for querying the current request's session state
 * without coupling callers to {@code identity.service}.
 */
public interface AuthSessionQueryApi {

    record SessionSnapshot(
            boolean authenticated,
            boolean authRequired,
            String registrationMode,
            UUID currentSessionId,
            CurrentUser user
    ) {
    }

    SessionSnapshot getCurrentSessionSnapshot();
}
