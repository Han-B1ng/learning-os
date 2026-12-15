package com.learningos.identity.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.identity.api.AuthSessionQueryApi;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class AuthSessionQueryServiceImpl implements AuthSessionQueryApi {

    private final CurrentUserProvider currentUserProvider;
    private final JwtCurrentUserProvider jwtCurrentUserProvider;

    public AuthSessionQueryServiceImpl(
            CurrentUserProvider currentUserProvider,
            JwtCurrentUserProvider jwtCurrentUserProvider
    ) {
        this.currentUserProvider = currentUserProvider;
        this.jwtCurrentUserProvider = jwtCurrentUserProvider;
    }

    @Override
    public SessionSnapshot getCurrentSessionSnapshot() {
        Optional<CurrentUser> user = currentUserProvider.getCurrentUser();
        UUID sessionId = jwtCurrentUserProvider.getCurrentSessionId().orElse(null);
        return new SessionSnapshot(
                user.isPresent(),
                jwtCurrentUserProvider.isAuthRequired(),
                AuthService.REGISTRATION_MODE,
                user.isPresent() ? sessionId : null,
                user.orElse(null)
        );
    }
}
