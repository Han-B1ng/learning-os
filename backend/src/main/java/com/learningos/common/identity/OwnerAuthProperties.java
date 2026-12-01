package com.learningos.common.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.http.ResponseCookie;

import java.util.UUID;

@ConfigurationProperties(prefix = "learningos.owner-auth")
public record OwnerAuthProperties(
        boolean enabled,
        String passcode,
        String sessionSecret,
        String cookieName,
        boolean cookieSecure,
        int ttlDays,
        UUID userId,
        String email,
        String displayName
) {
    static final int MAX_PASSCODE_LENGTH = 1024;

    public OwnerAuthProperties {
        if (enabled) {
            if (passcode == null || passcode.isBlank() || passcode.length() < 12
                    || passcode.length() > MAX_PASSCODE_LENGTH) {
                throw new IllegalArgumentException("Owner passcode must contain 12 to 1024 characters");
            }
            if (sessionSecret == null || sessionSecret.isBlank() || sessionSecret.length() < 32) {
                throw new IllegalArgumentException("Owner session signing secret must contain at least 32 characters");
            }
            if (ttlDays < 1 || userId == null || email == null || email.isBlank()
                    || displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException("Owner ID, email, display name and a positive session TTL are required");
            }
            ResponseCookie.from(cookieName, "").build();
        }
    }

    @Override
    public String toString() {
        return "OwnerAuthProperties[enabled=" + enabled + "]";
    }
}
