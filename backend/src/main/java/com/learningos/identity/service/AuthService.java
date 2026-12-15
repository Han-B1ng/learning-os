package com.learningos.identity.service;

import com.learningos.common.event.AuthSessionInvalidatedEvent;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import com.learningos.common.identity.AuthProperties;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.JwtTokenService;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.common.web.TooManyRequestsException;
import com.learningos.common.web.UnauthorizedException;
import com.learningos.identity.mapper.AuthRefreshSessionMapper;
import com.learningos.identity.mapper.UserInviteMapper;
import com.learningos.identity.mapper.UserMapper;
import com.learningos.workspace.api.WorkspaceAccessApi;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AuthService {

    public static final String REFRESH_TOKEN_PREFIX = "los_rt_";
    public static final String REGISTRATION_MODE = "invite_only";
    public static final Duration REFRESH_ROTATION_GRACE_WINDOW = Duration.ofSeconds(8);
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 128;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AuthProperties authProperties;
    private final CurrentUserProvider currentUserProvider;
    private final JwtCurrentUserProvider jwtCurrentUserProvider;
    private final UserMapper userMapper;
    private final AuthRefreshSessionMapper refreshSessionMapper;
    private final UserInviteMapper userInviteMapper;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final PasswordEncoder passwordEncoder;
    private final UuidV7IdentifierGenerator idGenerator;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthRateLimiter rateLimiter = new AuthRateLimiter(Clock.systemUTC());
    private final AuthRateLimiter registerRateLimiter = new AuthRateLimiter(Clock.systemUTC());

    public AuthService(
            AuthProperties authProperties,
            CurrentUserProvider currentUserProvider,
            JwtCurrentUserProvider jwtCurrentUserProvider,
            UserMapper userMapper,
            AuthRefreshSessionMapper refreshSessionMapper,
            UserInviteMapper userInviteMapper,
            WorkspaceAccessApi workspaceAccessApi,
            PasswordEncoder passwordEncoder,
            UuidV7IdentifierGenerator idGenerator,
            ApplicationEventPublisher eventPublisher
    ) {
        this.authProperties = authProperties;
        this.currentUserProvider = currentUserProvider;
        this.jwtCurrentUserProvider = jwtCurrentUserProvider;
        this.userMapper = userMapper;
        this.refreshSessionMapper = refreshSessionMapper;
        this.userInviteMapper = userInviteMapper;
        this.workspaceAccessApi = workspaceAccessApi;
        this.passwordEncoder = passwordEncoder;
        this.idGenerator = idGenerator;
        this.eventPublisher = eventPublisher;
    }

    public record SessionState(
            boolean authenticated,
            boolean authRequired,
            String registrationMode,
            UUID currentSessionId,
            CurrentUser user
    ) {
    }

    public record AuthTokenResponse(
            SessionState session,
            String accessToken,
            String refreshToken,
            Instant expiresAt
    ) {
    }

    public record AuthIssuedResult(
            AuthTokenResponse body,
            List<ResponseCookie> cookies
    ) {
    }

    public record AuthFailureResult(
            int status,
            String code,
            String message,
            long retryAfterSeconds
    ) {
    }

    public record LoginOutcome(AuthIssuedResult success, AuthFailureResult failure) {
        public boolean isSuccess() {
            return success != null;
        }
    }

    public record ActiveSessionView(
            UUID id,
            String deviceLabel,
            String ipSummary,
            Instant lastActiveAt,
            Instant createdAt,
            Instant expiresAt,
            boolean current
    ) {
    }

    public record RevokeOthersResponse(int revokedCount) {
    }

    public record ChangePasswordResult(
            SessionState session,
            String accessToken,
            Instant expiresAt,
            ResponseCookie accessCookie
    ) {
    }

    public SessionState getSessionState() {
        Optional<CurrentUser> user = currentUserProvider.getCurrentUser();
        UUID sessionId = jwtCurrentUserProvider.getCurrentSessionId().orElse(null);
        return new SessionState(
                user.isPresent(),
                jwtCurrentUserProvider.isAuthRequired(),
                REGISTRATION_MODE,
                user.isPresent() ? sessionId : null,
                user.orElse(null)
        );
    }

    @Transactional
    public LoginOutcome login(String rawEmail, String rawPassword, String deviceLabel, HttpServletRequest request) {
        String ip = clientIp(request);
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);

        long blocked = rateLimiter.checkBlockedSeconds(ip, email);
        if (blocked > 0) {
            return new LoginOutcome(null, new AuthFailureResult(
                    429, "TOO_MANY_REQUESTS", "Too many login attempts. Please try again later.", blocked));
        }

        if (email.isEmpty() || rawPassword == null || rawPassword.isEmpty() || rawPassword.length() > MAX_PASSWORD_LENGTH) {
            long retry = rateLimiter.recordOutcome(ip, email, false);
            if (retry > 0) {
                return new LoginOutcome(null, new AuthFailureResult(
                        429, "TOO_MANY_REQUESTS", "Too many login attempts. Please try again later.", retry));
            }
            return new LoginOutcome(null, new AuthFailureResult(
                    401, "UNAUTHORIZED", "Invalid email or password", 0));
        }

        UserMapper.UserRow user = userMapper.findByEmailIgnoreCase(email);
        boolean passwordOk = user != null
                && user.getPasswordHash() != null
                && passwordEncoder.matches(rawPassword, user.getPasswordHash());

        if (!passwordOk) {
            long retry = rateLimiter.recordOutcome(ip, email, false);
            if (retry > 0) {
                return new LoginOutcome(null, new AuthFailureResult(
                        429, "TOO_MANY_REQUESTS", "Too many login attempts. Please try again later.", retry));
            }
            return new LoginOutcome(null, new AuthFailureResult(
                    401, "UNAUTHORIZED", "Invalid email or password", 0));
        }

        if (!"active".equals(user.getStatus())) {
            return new LoginOutcome(null, new AuthFailureResult(
                    403, "ACCOUNT_DISABLED", "This account has been disabled by an administrator", 0));
        }

        rateLimiter.recordOutcome(ip, email, true);
        userMapper.updateLastLoginAt(user.getId());
        AuthIssuedResult issued = issueSessionForUser(user, null, deviceLabel, request);
        return new LoginOutcome(issued, null);
    }

    @Transactional
    public AuthIssuedResult register(
            String rawEmail,
            String rawDisplayName,
            String rawPassword,
            String rawInviteCode,
            String deviceLabel,
            HttpServletRequest request
    ) {
        String ip = clientIp(request);
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        long blocked = registerRateLimiter.checkBlockedSeconds(ip, email.isEmpty() ? null : email);
        if (blocked > 0) {
            throw new TooManyRequestsException("Too many registration attempts. Please try again later.", blocked);
        }

        if (!EMAIL_PATTERN.matcher(email).matches() || email.length() > 255) {
            throw new IllegalArgumentException("Please enter a valid email address");
        }
        String displayName = rawDisplayName == null ? "" : rawDisplayName.trim();
        if (displayName.isEmpty() || displayName.length() > 80) {
            throw new IllegalArgumentException("Display name must be 1 to 80 characters");
        }
        validatePasswordStrength(rawPassword);

        // Strict anti-enumeration order: validate & consume invite code BEFORE checking email existence.
        // If email already exists, throwing ConflictException rolls back the transaction so the invite is not burned.
        String inviteCode = rawInviteCode == null ? "" : rawInviteCode.trim().toUpperCase(Locale.ROOT);
        int consumed = inviteCode.isEmpty() ? 0 : userInviteMapper.consumeInviteAtomic(inviteCode);
        if (consumed == 0) {
            long retry = registerRateLimiter.recordOutcome(ip, email, false);
            if (retry > 0) {
                throw new TooManyRequestsException("Too many registration attempts. Please try again later.", retry);
            }
            throw new IllegalArgumentException("Invite code is invalid, expired, revoked, or exhausted");
        }

        if (userMapper.findByEmailIgnoreCase(email) != null) {
            throw new ConflictException("An account with this email already exists");
        }

        registerRateLimiter.recordOutcome(ip, email, true);

        UUID userId = idGenerator.generateUuid();
        String passwordHash = passwordEncoder.encode(rawPassword);
        userMapper.insertUser(userId, email, displayName, passwordHash, "user", "active");
        userMapper.updateLastLoginAt(userId);

        // Automatically provision an isolated default personal workspace with 6 workflow statuses & templates
        workspaceAccessApi.createDefaultPersonalWorkspace(userId);

        UserMapper.UserRow created = userMapper.findById(userId);
        return issueSessionForUser(created, null, deviceLabel, request);
    }

    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthIssuedResult refresh(String bodyRefreshToken, HttpServletRequest request) {
        String rawRefreshToken = jwtCurrentUserProvider.extractRefreshTokenCookie(request);
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            rawRefreshToken = bodyRefreshToken != null ? bodyRefreshToken.trim() : null;
        }
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token missing");
        }

        String tokenHash = sha256Hex(rawRefreshToken);
        AuthRefreshSessionMapper.RefreshSessionRow session = refreshSessionMapper.findByTokenSha256ForUpdate(tokenHash);
        if (session == null) {
            throw new UnauthorizedException("Invalid refresh session");
        }

        Instant now = Instant.now();

        // Already-rotated token submitted again: allow a brief concurrent grace window so
        // simultaneous multi-tab refreshes do not falsely revoke the entire token family.
        // Any reuse outside the grace window (or when the replacement is no longer active)
        // is treated as a replay attack and revokes the entire token family immediately.
        if (session.getReplacedById() != null) {
            boolean withinGraceWindow = session.getRevokedAt() != null
                    && !now.isAfter(session.getRevokedAt().plus(REFRESH_ROTATION_GRACE_WINDOW));
            if (withinGraceWindow) {
                AuthRefreshSessionMapper.RefreshSessionRow replacement =
                        refreshSessionMapper.findById(session.getReplacedById());
                if (replacement != null
                        && replacement.getRevokedAt() == null
                        && replacement.getExpiresAt().isAfter(now)) {
                    UserMapper.UserRow user = userMapper.findById(session.getUserId());
                    if (user == null || !"active".equals(user.getStatus())) {
                        refreshSessionMapper.revokeAllByUser(session.getUserId());
                        eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(session.getUserId()));
                        throw new UnauthorizedException("User account is inactive");
                    }
                    return issueGraceAccessForExistingSession(user, replacement);
                }
            }
            refreshSessionMapper.revokeFamily(session.getTokenFamilyId());
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(session.getUserId()));
            throw new UnauthorizedException("Refresh token reuse detected; session family revoked");
        }

        if (session.getRevokedAt() != null || !session.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException("Refresh session expired or revoked");
        }

        UserMapper.UserRow user = userMapper.findById(session.getUserId());
        if (user == null || !"active".equals(user.getStatus())) {
            refreshSessionMapper.revokeAllByUser(session.getUserId());
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(session.getUserId()));
            throw new UnauthorizedException("User account is inactive");
        }

        AuthIssuedResult issued = issueSessionForUser(user, session.getTokenFamilyId(), session.getDeviceLabel(), request);
        UUID newSessionId = issued.body().session().currentSessionId();
        refreshSessionMapper.markReplaced(session.getId(), newSessionId);
        jwtCurrentUserProvider.evictSession(session.getId(), session.getUserId());
        return issued;
    }

    @Transactional
    public List<ResponseCookie> logout(HttpServletRequest request) {
        String refreshCookie = jwtCurrentUserProvider.extractRefreshTokenCookie(request);
        if (refreshCookie != null && !refreshCookie.isBlank()) {
            AuthRefreshSessionMapper.RefreshSessionRow session =
                    refreshSessionMapper.findByTokenSha256ForUpdate(sha256Hex(refreshCookie));
            if (session != null && session.getRevokedAt() == null) {
                refreshSessionMapper.revokeById(session.getId());
                eventPublisher.publishEvent(AuthSessionInvalidatedEvent.singleSession(session.getUserId(), session.getId()));
            }
        } else {
            Optional<CurrentUser> currentUser = currentUserProvider.getCurrentUser();
            jwtCurrentUserProvider.getCurrentSessionId().ifPresent(sessionId -> {
                refreshSessionMapper.revokeById(sessionId);
                UUID userId = currentUser.map(CurrentUser::id).orElse(null);
                eventPublisher.publishEvent(AuthSessionInvalidatedEvent.singleSession(userId, sessionId));
            });
        }

        List<ResponseCookie> cookies = new ArrayList<>();
        cookies.add(clearAccessCookie());
        cookies.add(clearRefreshCookie());
        if (jwtCurrentUserProvider.isDevIdentityFallbackEnabled()) {
            cookies.add(devLoggedOutCookie("1", Duration.ofDays(7)));
        }
        return cookies;
    }

    @Transactional
    public CurrentUser updateProfile(String rawDisplayName) {
        CurrentUser current = currentUserProvider.requireCurrentUser();
        String displayName = rawDisplayName == null ? "" : rawDisplayName.trim();
        if (displayName.isEmpty() || displayName.length() > 80) {
            throw new IllegalArgumentException("Display name must be 1 to 80 characters");
        }
        userMapper.updateDisplayName(current.id(), displayName);
        jwtCurrentUserProvider.evictUser(current.id());
        UserMapper.UserRow updated = userMapper.findById(current.id());
        if (updated == null) {
            throw new ResourceNotFoundException("User not found");
        }
        return new CurrentUser(updated.getId(), updated.getEmail(), updated.getDisplayName(), updated.getSystemRole());
    }

    @Transactional
    public ChangePasswordResult changePassword(String currentPassword, String newPassword) {
        CurrentUser current = currentUserProvider.requireCurrentUser();
        validatePasswordStrength(newPassword);

        UserMapper.UserRow user = userMapper.findById(current.id());
        if (user == null || user.getPasswordHash() == null) {
            throw new UnauthorizedException("Password login is not configured for this account");
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        String newHash = passwordEncoder.encode(newPassword);
        userMapper.updatePasswordAndBumpVersion(user.getId(), newHash);
        jwtCurrentUserProvider.evictUser(user.getId());

        UUID currentSessionId = jwtCurrentUserProvider.getCurrentSessionId().orElse(null);
        if (currentSessionId != null) {
            refreshSessionMapper.revokeAllOtherByUser(user.getId(), currentSessionId);
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allOtherSessions(user.getId(), currentSessionId));
        } else {
            refreshSessionMapper.revokeAllByUser(user.getId());
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(user.getId()));
        }

        UserMapper.UserRow refreshed = userMapper.findById(user.getId());
        JwtTokenService.IssuedAccessToken access = jwtCurrentUserProvider.jwtTokenService().issueAccessToken(
                refreshed.getId(),
                refreshed.getEmail(),
                refreshed.getDisplayName(),
                refreshed.getSystemRole(),
                refreshed.getTokenVersion(),
                currentSessionId
        );
        CurrentUser updatedUser = new CurrentUser(
                refreshed.getId(), refreshed.getEmail(), refreshed.getDisplayName(), refreshed.getSystemRole());
        SessionState sessionState = new SessionState(
                true, jwtCurrentUserProvider.isAuthRequired(), REGISTRATION_MODE, currentSessionId, updatedUser);
        return new ChangePasswordResult(
                sessionState,
                access.token(),
                access.expiresAt(),
                buildAccessCookie(access.token())
        );
    }

    public List<ActiveSessionView> listActiveSessions() {
        CurrentUser current = currentUserProvider.requireCurrentUser();
        UUID currentSessionId = jwtCurrentUserProvider.getCurrentSessionId().orElse(null);
        return refreshSessionMapper.findActiveByUser(current.id()).stream()
                .map(row -> new ActiveSessionView(
                        row.getId(),
                        row.getDeviceLabel(),
                        row.getIpSummary(),
                        row.getLastActiveAt(),
                        row.getCreatedAt(),
                        row.getExpiresAt(),
                        row.getId().equals(currentSessionId)
                ))
                .toList();
    }

    @Transactional
    public void revokeSession(UUID sessionId) {
        CurrentUser current = currentUserProvider.requireCurrentUser();
        int revoked = refreshSessionMapper.revokeByIdAndUser(sessionId, current.id());
        if (revoked == 0) {
            throw new ResourceNotFoundException("Active session not found");
        }
        eventPublisher.publishEvent(AuthSessionInvalidatedEvent.singleSession(current.id(), sessionId));
    }

    @Transactional
    public RevokeOthersResponse revokeOtherSessions() {
        CurrentUser current = currentUserProvider.requireCurrentUser();
        UUID currentSessionId = jwtCurrentUserProvider.getCurrentSessionId().orElse(null);
        int count = currentSessionId != null
                ? refreshSessionMapper.revokeAllOtherByUser(current.id(), currentSessionId)
                : refreshSessionMapper.revokeAllByUser(current.id());
        if (currentSessionId != null) {
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allOtherSessions(current.id(), currentSessionId));
        } else {
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(current.id()));
        }
        return new RevokeOthersResponse(count);
    }

    private AuthIssuedResult issueGraceAccessForExistingSession(
            UserMapper.UserRow user,
            AuthRefreshSessionMapper.RefreshSessionRow activeSession
    ) {
        JwtTokenService.IssuedAccessToken access = jwtCurrentUserProvider.jwtTokenService().issueAccessToken(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getSystemRole(),
                user.getTokenVersion(),
                activeSession.getId()
        );
        CurrentUser currentUser = new CurrentUser(
                user.getId(), user.getEmail(), user.getDisplayName(), user.getSystemRole());
        SessionState sessionState = new SessionState(
                true,
                jwtCurrentUserProvider.isAuthRequired(),
                REGISTRATION_MODE,
                activeSession.getId(),
                currentUser
        );
        AuthTokenResponse body = new AuthTokenResponse(
                sessionState,
                access.token(),
                null,
                access.expiresAt()
        );
        List<ResponseCookie> cookies = new ArrayList<>();
        cookies.add(buildAccessCookie(access.token()));
        if (jwtCurrentUserProvider.isDevIdentityFallbackEnabled()) {
            cookies.add(devLoggedOutCookie("", Duration.ZERO));
        }
        return new AuthIssuedResult(body, cookies);
    }

    private AuthIssuedResult issueSessionForUser(
            UserMapper.UserRow user,
            UUID existingFamilyId,
            String requestedDeviceLabel,
            HttpServletRequest request
    ) {
        UUID sessionId = idGenerator.generateUuid();
        UUID familyId = existingFamilyId != null ? existingFamilyId : idGenerator.generateUuid();
        String plainRefreshToken = generateRefreshToken();
        String refreshSha256 = sha256Hex(plainRefreshToken);
        Instant refreshExpiresAt = Instant.now().plus(Duration.ofDays(authProperties.refreshTtlDays()));

        String userAgent = request != null ? truncate(request.getHeader("User-Agent"), 512) : null;
        String deviceLabel = resolveDeviceLabel(requestedDeviceLabel, userAgent);
        String ipSummary = truncate(clientIp(request), 64);

        refreshSessionMapper.insert(
                sessionId,
                user.getId(),
                familyId,
                refreshSha256,
                deviceLabel,
                userAgent,
                ipSummary,
                refreshExpiresAt
        );

        JwtTokenService.IssuedAccessToken access = jwtCurrentUserProvider.jwtTokenService().issueAccessToken(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getSystemRole(),
                user.getTokenVersion(),
                sessionId
        );

        CurrentUser currentUser = new CurrentUser(
                user.getId(), user.getEmail(), user.getDisplayName(), user.getSystemRole());
        SessionState sessionState = new SessionState(
                true,
                jwtCurrentUserProvider.isAuthRequired(),
                REGISTRATION_MODE,
                sessionId,
                currentUser
        );
        AuthTokenResponse body = new AuthTokenResponse(
                sessionState,
                access.token(),
                plainRefreshToken,
                access.expiresAt()
        );

        List<ResponseCookie> cookies = new ArrayList<>();
        cookies.add(buildAccessCookie(access.token()));
        cookies.add(buildRefreshCookie(plainRefreshToken));
        if (jwtCurrentUserProvider.isDevIdentityFallbackEnabled()) {
            cookies.add(devLoggedOutCookie("", Duration.ZERO));
        }
        return new AuthIssuedResult(body, cookies);
    }

    private ResponseCookie buildAccessCookie(String jwt) {
        return ResponseCookie.from(authProperties.accessCookieName(), jwt)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/api")
                .maxAge(Duration.ofMinutes(authProperties.accessTtlMinutes()))
                .build();
    }

    private ResponseCookie clearAccessCookie() {
        return ResponseCookie.from(authProperties.accessCookieName(), "")
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/api")
                .maxAge(Duration.ZERO)
                .build();
    }

    private ResponseCookie buildRefreshCookie(String refreshToken) {
        return ResponseCookie.from(authProperties.refreshCookieName(), refreshToken)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(Duration.ofDays(authProperties.refreshTtlDays()))
                .build();
    }

    private ResponseCookie clearRefreshCookie() {
        return ResponseCookie.from(authProperties.refreshCookieName(), "")
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(Duration.ZERO)
                .build();
    }

    private ResponseCookie devLoggedOutCookie(String value, Duration maxAge) {
        return ResponseCookie.from(JwtCurrentUserProvider.DEV_LOGGED_OUT_COOKIE, value)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }

    private static void validatePasswordStrength(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must be between " + MIN_PASSWORD_LENGTH + " and " + MAX_PASSWORD_LENGTH + " characters");
        }
    }

    private static String generateRefreshToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return REFRESH_TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String resolveDeviceLabel(String requested, String userAgent) {
        if (requested != null && !requested.isBlank()) {
            return truncate(requested.trim(), 160);
        }
        if (userAgent == null || userAgent.isBlank()) {
            return "Unknown Device";
        }
        if (userAgent.contains("LearningOS-Desktop")) {
            return "Learning OS Desktop";
        }
        String os = "Unknown OS";
        if (userAgent.contains("Macintosh") || userAgent.contains("Mac OS X")) {
            os = "macOS";
        } else if (userAgent.contains("Windows")) {
            os = "Windows";
        } else if (userAgent.contains("iPhone") || userAgent.contains("iPad")) {
            os = "iOS";
        } else if (userAgent.contains("Android")) {
            os = "Android";
        } else if (userAgent.contains("Linux")) {
            os = "Linux";
        }
        String browser = "Browser";
        if (userAgent.contains("Edg/")) {
            browser = "Edge";
        } else if (userAgent.contains("Chrome/") && !userAgent.contains("Chromium/")) {
            browser = "Chrome";
        } else if (userAgent.contains("Firefox/")) {
            browser = "Firefox";
        } else if (userAgent.contains("Safari/") && !userAgent.contains("Chrome/")) {
            browser = "Safari";
        }
        return truncate(browser + " on " + os, 160);
    }

    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remote = request.getRemoteAddr();
        return (remote == null || remote.isBlank()) ? "unknown" : remote.trim();
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    private static byte[] sha256Bytes(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String sha256Hex(String value) {
        return HexFormat.of().formatHex(sha256Bytes(value));
    }
}
