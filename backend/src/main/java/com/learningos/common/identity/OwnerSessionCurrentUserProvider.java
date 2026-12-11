package com.learningos.common.identity;

import jakarta.servlet.http.Cookie;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

@Component
@Profile("prod")
@ConditionalOnProperty(prefix = "learningos.auth", name = "jwt-provider-enabled", havingValue = "false", matchIfMissing = true)
@EnableConfigurationProperties(OwnerAuthProperties.class)
public class OwnerSessionCurrentUserProvider implements CurrentUserProvider {
    private final OwnerAuthProperties properties;
    private final CurrentUser owner;
    private final OwnerSessionTokens tokens;
    private final byte[] passcodeDigest;

    public OwnerSessionCurrentUserProvider(OwnerAuthProperties properties) {
        this.properties = properties;
        this.owner = new CurrentUser(properties.userId(), properties.email(), properties.displayName());
        this.tokens = properties.enabled()
                ? new OwnerSessionTokens(properties.sessionSecret(), owner.id(), lifetime(), Clock.systemUTC())
                : null;
        this.passcodeDigest = properties.enabled() ? digest(properties.passcode()) : new byte[0];
    }

    @Override
    public Optional<CurrentUser> getCurrentUser() {
        if (!isEnabled() || !(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return Optional.empty();
        }
        Cookie[] cookies = attrs.getRequest().getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        Cookie sessionCookie = null;
        for (Cookie cookie : cookies) {
            if (properties.cookieName().equals(cookie.getName())) {
                if (sessionCookie != null) {
                    return Optional.empty();
                }
                sessionCookie = cookie;
            }
        }
        return sessionCookie != null && tokens.isValid(sessionCookie.getValue())
                ? Optional.of(owner)
                : Optional.empty();
    }

    public boolean isEnabled() {
        return properties.enabled();
    }

    public CurrentUser owner() {
        return owner;
    }

    public boolean matchesPasscode(String candidate) {
        return isEnabled() && candidate != null && candidate.length() <= OwnerAuthProperties.MAX_PASSCODE_LENGTH
                && MessageDigest.isEqual(passcodeDigest, digest(candidate));
    }

    public ResponseCookie issueCookie() {
        return cookie(tokens.issue(), lifetime());
    }

    public ResponseCookie clearCookie() {
        return cookie("", Duration.ZERO);
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Lax")
                .path("/api")
                .maxAge(maxAge)
                .build();
    }

    private Duration lifetime() {
        return Duration.ofDays(properties.ttlDays());
    }

    private static byte[] digest(String passcode) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(passcode.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }
}
