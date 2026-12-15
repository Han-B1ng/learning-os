package com.learningos.identity.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.event.AuthSessionInvalidatedEvent;
import com.learningos.common.identity.AuthProperties;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.FixedTestIdentityProperties;
import com.learningos.common.identity.JwtTokenService;
import com.learningos.common.identity.OwnerAuthProperties;
import com.learningos.identity.mapper.AuthRefreshSessionMapper;
import com.learningos.identity.mapper.UserMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Primary multi-user JWT authentication provider implementing {@link CurrentUserProvider}.
 * Resolves identity from {@code Authorization: Bearer <jwt>} or the {@code los_access_token} HttpOnly cookie,
 * verifies live user {@code status == 'active'} and {@code token_version}, and only falls back to
 * local dev/test identity outside {@code prod} when no explicit JWT is presented and the user has not logged out.
 */
@Component
@EnableConfigurationProperties({AuthProperties.class, OwnerAuthProperties.class, FixedTestIdentityProperties.class})
public class JwtCurrentUserProvider implements CurrentUserProvider {

    public static final String DEV_LOGGED_OUT_COOKIE = "los_dev_logged_out";
    private static final String REQUEST_AUTH_CONTEXT_ATTR = JwtCurrentUserProvider.class.getName() + ".AUTH_CONTEXT";
    private static final int MAX_CACHE_ENTRIES = 2048;
    private static final long CACHE_TTL_NANOS = Duration.ofSeconds(30).toNanos();

    private final AuthProperties authProperties;
    private final FixedTestIdentityProperties devIdentityProperties;
    private final Environment environment;
    private final UserMapper userMapper;
    private final AuthRefreshSessionMapper refreshSessionMapper;
    private final JwtTokenService jwtTokenService;
    private final ConcurrentHashMap<UUID, CachedEntry<UserMapper.UserRow>> userCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<SessionCacheKey, CachedEntry<Boolean>> activeSessionCache = new ConcurrentHashMap<>();

    public JwtCurrentUserProvider(
            AuthProperties authProperties,
            FixedTestIdentityProperties devIdentityProperties,
            Environment environment,
            UserMapper userMapper,
            AuthRefreshSessionMapper refreshSessionMapper,
            ObjectMapper objectMapper
    ) {
        this.authProperties = authProperties;
        this.devIdentityProperties = devIdentityProperties;
        this.environment = environment;
        this.userMapper = userMapper;
        this.refreshSessionMapper = refreshSessionMapper;
        this.jwtTokenService = new JwtTokenService(
                authProperties.jwtSecret(),
                Duration.ofMinutes(authProperties.accessTtlMinutes()),
                Clock.systemUTC(),
                objectMapper
        );
    }

    public JwtTokenService jwtTokenService() {
        return jwtTokenService;
    }

    public boolean isDevIdentityFallbackEnabled() {
        return environment.acceptsProfiles(Profiles.of("(dev | test) & !prod"))
                && devIdentityProperties.enabled()
                && devIdentityProperties.userId() != null;
    }

    public boolean isAuthRequired() {
        return !isDevIdentityFallbackEnabled();
    }

    @Override
    public Optional<CurrentUser> getCurrentUser() {
        Optional<AuthenticatedContext> context = resolveAuthenticatedContext();
        return context.map(AuthenticatedContext::user);
    }

    @Override
    public Optional<UUID> getCurrentSessionId() {
        return resolveAuthenticatedContext().flatMap(ctx -> Optional.ofNullable(ctx.sessionId()));
    }

    public record AuthenticatedContext(CurrentUser user, UUID sessionId) {
    }

    private record SessionCacheKey(UUID sessionId, UUID userId) {
    }

    private record CachedEntry<T>(T value, long expiresAtNanos) {
        boolean isExpired(long nowNanos) {
            return nowNanos > expiresAtNanos;
        }
    }

    @EventListener
    public void onAuthSessionInvalidated(AuthSessionInvalidatedEvent event) {
        if (event == null) {
            return;
        }
        Runnable evictAction;
        if (event.revokedSessionId() != null) {
            evictAction = () -> evictSessionImmediate(event.revokedSessionId(), event.userId());
        } else if (event.keepSessionId() != null && event.userId() != null) {
            evictAction = () -> evictOtherSessionsImmediate(event.userId(), event.keepSessionId());
        } else if (event.userId() != null) {
            evictAction = () -> evictUserImmediate(event.userId());
        } else {
            return;
        }
        evictNowAndAfterCommit(evictAction);
    }

    public void evictUser(UUID userId) {
        if (userId == null) {
            return;
        }
        evictNowAndAfterCommit(() -> evictUserImmediate(userId));
    }

    public void evictSession(UUID sessionId, UUID userId) {
        if (sessionId == null) {
            return;
        }
        evictNowAndAfterCommit(() -> evictSessionImmediate(sessionId, userId));
    }

    public void evictOtherSessions(UUID userId, UUID keepSessionId) {
        if (userId == null) {
            return;
        }
        evictNowAndAfterCommit(() -> evictOtherSessionsImmediate(userId, keepSessionId));
    }

    public void clearAllCaches() {
        userCache.clear();
        activeSessionCache.clear();
        clearCurrentRequestContextAttr();
    }

    private void evictNowAndAfterCommit(Runnable action) {
        action.run();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        }
    }

    private void evictUserImmediate(UUID userId) {
        userCache.remove(userId);
        activeSessionCache.keySet().removeIf(key -> userId.equals(key.userId()));
        clearCurrentRequestContextAttr();
    }

    private void evictSessionImmediate(UUID sessionId, UUID userId) {
        if (userId != null) {
            activeSessionCache.remove(new SessionCacheKey(sessionId, userId));
        } else {
            activeSessionCache.keySet().removeIf(key -> sessionId.equals(key.sessionId()));
        }
        clearCurrentRequestContextAttr();
    }

    private void evictOtherSessionsImmediate(UUID userId, UUID keepSessionId) {
        activeSessionCache.keySet().removeIf(
                key -> userId.equals(key.userId()) && !key.sessionId().equals(keepSessionId)
        );
        clearCurrentRequestContextAttr();
    }

    private void clearCurrentRequestContextAttr() {
        HttpServletRequest request = currentHttpRequest();
        if (request != null) {
            request.removeAttribute(REQUEST_AUTH_CONTEXT_ATTR);
        }
    }

    @SuppressWarnings("unchecked")
    private Optional<AuthenticatedContext> resolveAuthenticatedContext() {
        HttpServletRequest request = currentHttpRequest();
        if (request != null) {
            Object cached = request.getAttribute(REQUEST_AUTH_CONTEXT_ATTR);
            if (cached instanceof Optional<?> opt) {
                return (Optional<AuthenticatedContext>) opt;
            }
            Optional<AuthenticatedContext> resolved = resolveAuthenticatedContextUncached(request);
            request.setAttribute(REQUEST_AUTH_CONTEXT_ATTR, resolved);
            return resolved;
        }
        return resolveAuthenticatedContextUncached(null);
    }

    private Optional<AuthenticatedContext> resolveAuthenticatedContextUncached(HttpServletRequest request) {
        if (request != null) {
            TokenExtraction extracted = extractAccessToken(request);
            if (extracted.duplicateCookie()) {
                return Optional.empty();
            }
            if (extracted.token() != null) {
                // Explicit JWT presented: never fall back to dev identity if invalid/expired/revoked.
                return verifyTokenAgainstDatabase(extracted.token());
            }
            if (hasCookieWithValue(request, DEV_LOGGED_OUT_COOKIE, "1")) {
                return Optional.empty();
            }
        }

        if (isDevIdentityFallbackEnabled()) {
            UUID devUserId = devIdentityProperties.userId();
            UserMapper.UserRow row = loadActiveUser(devUserId);
            if (row != null) {
                return Optional.of(new AuthenticatedContext(
                        new CurrentUser(row.getId(), row.getEmail(), row.getDisplayName(), row.getSystemRole()),
                        null
                ));
            }
            UserMapper.UserRow rawRow = userMapper.findById(devUserId);
            if (rawRow != null && !"active".equals(rawRow.getStatus())) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedContext(
                    new CurrentUser(
                            devUserId,
                            devIdentityProperties.email(),
                            devIdentityProperties.displayName(),
                            "admin"
                    ),
                    null
            ));
        }

        return Optional.empty();
    }

    private Optional<AuthenticatedContext> verifyTokenAgainstDatabase(String token) {
        Optional<JwtTokenService.AccessClaims> claimsOpt = jwtTokenService.verifyAccessToken(token);
        if (claimsOpt.isEmpty()) {
            return Optional.empty();
        }
        JwtTokenService.AccessClaims claims = claimsOpt.get();
        UserMapper.UserRow row = loadActiveUser(claims.userId());
        if (row == null) {
            return Optional.empty();
        }
        if (row.getTokenVersion() != claims.tokenVersion()) {
            return Optional.empty();
        }
        if (claims.sessionId() != null && !isActiveSessionCached(claims.sessionId(), row.getId())) {
            return Optional.empty();
        }
        CurrentUser user = new CurrentUser(
                row.getId(),
                row.getEmail(),
                row.getDisplayName(),
                row.getSystemRole()
        );
        return Optional.of(new AuthenticatedContext(user, claims.sessionId()));
    }

    private UserMapper.UserRow loadActiveUser(UUID userId) {
        long now = System.nanoTime();
        CachedEntry<UserMapper.UserRow> cached = userCache.get(userId);
        if (cached != null) {
            if (!cached.isExpired(now)) {
                return cached.value();
            }
            userCache.remove(userId, cached);
        }
        UserMapper.UserRow row = userMapper.findById(userId);
        if (row == null || !"active".equals(row.getStatus())) {
            return null;
        }
        putBounded(userCache, userId, row, now);
        return row;
    }

    private boolean isActiveSessionCached(UUID sessionId, UUID userId) {
        SessionCacheKey key = new SessionCacheKey(sessionId, userId);
        long now = System.nanoTime();
        CachedEntry<Boolean> cached = activeSessionCache.get(key);
        if (cached != null) {
            if (!cached.isExpired(now)) {
                return Boolean.TRUE.equals(cached.value());
            }
            activeSessionCache.remove(key, cached);
        }
        boolean active = refreshSessionMapper.isActiveSession(sessionId, userId);
        if (active) {
            putBounded(activeSessionCache, key, Boolean.TRUE, now);
        }
        return active;
    }

    private static <K, V> void putBounded(ConcurrentHashMap<K, CachedEntry<V>> map, K key, V value, long nowNanos) {
        if (map.size() >= MAX_CACHE_ENTRIES) {
            map.entrySet().removeIf(entry -> entry.getValue().isExpired(nowNanos));
            if (map.size() >= MAX_CACHE_ENTRIES) {
                map.clear();
            }
        }
        map.put(key, new CachedEntry<>(value, nowNanos + CACHE_TTL_NANOS));
    }

    public String extractRefreshTokenCookie(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        String found = null;
        for (Cookie cookie : request.getCookies()) {
            if (authProperties.refreshCookieName().equals(cookie.getName())) {
                if (found != null) {
                    return null;
                }
                found = cookie.getValue();
            }
        }
        return (found == null || found.isBlank()) ? null : found;
    }

    private TokenExtraction extractAccessToken(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String bearer = authHeader.substring("Bearer ".length()).trim();
            if (!bearer.isEmpty() && !bearer.startsWith("los_mcp_") && !bearer.startsWith("los_ai_")) {
                return new TokenExtraction(bearer, false);
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return new TokenExtraction(null, false);
        }
        String cookieVal = null;
        for (Cookie cookie : cookies) {
            if (authProperties.accessCookieName().equals(cookie.getName())) {
                if (cookieVal != null) {
                    return new TokenExtraction(null, true);
                }
                cookieVal = cookie.getValue();
            }
        }
        if (cookieVal != null && !cookieVal.isBlank()) {
            return new TokenExtraction(cookieVal, false);
        }
        return new TokenExtraction(null, false);
    }

    private static boolean hasCookieWithValue(HttpServletRequest request, String name, String expected) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName()) && expected.equals(cookie.getValue())) {
                return true;
            }
        }
        return false;
    }

    private static HttpServletRequest currentHttpRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private record TokenExtraction(String token, boolean duplicateCookie) {
    }
}
