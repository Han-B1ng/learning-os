package com.learningos.identity.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.event.AuthSessionInvalidatedEvent;
import com.learningos.common.identity.AuthProperties;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.FixedTestIdentityProperties;
import com.learningos.common.identity.JwtTokenService;
import com.learningos.identity.mapper.AuthRefreshSessionMapper;
import com.learningos.identity.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtCurrentUserProviderCacheTest {

    private UserMapper userMapper;
    private AuthRefreshSessionMapper refreshSessionMapper;
    private JwtCurrentUserProvider provider;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        refreshSessionMapper = mock(AuthRefreshSessionMapper.class);
        AuthProperties authProps = new AuthProperties(
                true,
                "unit-test-jwt-secret-at-least-32-bytes-long",
                15,
                30,
                false,
                "los_access_token",
                "los_refresh_token",
                ""
        );
        FixedTestIdentityProperties devProps = new FixedTestIdentityProperties(
                false, null, "dev@example.com", "Dev"
        );
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        provider = new JwtCurrentUserProvider(
                authProps, devProps, env, userMapper, refreshSessionMapper, new ObjectMapper()
        );
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void repeatedRequestsHitCacheAndEvictionTakesEffectImmediately() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        UserMapper.UserRow activeRow = new UserMapper.UserRow();
        activeRow.setId(userId);
        activeRow.setEmail("learner@example.com");
        activeRow.setDisplayName("Learner");
        activeRow.setSystemRole("user");
        activeRow.setStatus("active");
        activeRow.setTokenVersion(1);

        when(userMapper.findById(userId)).thenReturn(activeRow);
        when(refreshSessionMapper.isActiveSession(sessionId, userId)).thenReturn(true);

        JwtTokenService.IssuedAccessToken issued = provider.jwtTokenService()
                .issueAccessToken(userId, "learner@example.com", "Learner", "user", 1, sessionId);

        // Request 1: cold cache -> 1 DB lookup for user + 1 for session; repeated call within same request -> 0 DB lookups
        bindRequestWithBearer(issued.token());
        Optional<CurrentUser> first = provider.getCurrentUser();
        Optional<UUID> firstSid = provider.getCurrentSessionId();
        assertThat(first).isPresent();
        assertThat(firstSid).contains(sessionId);

        // Request 2 (new HttpServletRequest): warm in-memory cache -> still 0 additional DB lookups
        bindRequestWithBearer(issued.token());
        assertThat(provider.getCurrentUser()).isPresent();
        verify(userMapper, times(1)).findById(userId);
        verify(refreshSessionMapper, times(1)).isActiveSession(sessionId, userId);

        // Revoke session via event -> immediate 0ms eviction
        when(refreshSessionMapper.isActiveSession(sessionId, userId)).thenReturn(false);
        provider.onAuthSessionInvalidated(AuthSessionInvalidatedEvent.singleSession(userId, sessionId));

        // Next request immediately sees revoked session -> empty (401)
        bindRequestWithBearer(issued.token());
        assertThat(provider.getCurrentUser()).isEmpty();
        verify(refreshSessionMapper, times(2)).isActiveSession(sessionId, userId);

        // Re-activate session, warm cache, then evict user (e.g., admin disabled account)
        when(refreshSessionMapper.isActiveSession(sessionId, userId)).thenReturn(true);
        bindRequestWithBearer(issued.token());
        assertThat(provider.getCurrentUser()).isPresent();

        activeRow.setStatus("disabled");
        provider.evictUser(userId);

        bindRequestWithBearer(issued.token());
        assertThat(provider.getCurrentUser()).isEmpty();
        verify(userMapper, times(2)).findById(userId);
    }

    private static void bindRequestWithBearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/workspaces");
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
