package com.learningos.common.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "learningos.auth")
public record AuthProperties(
        boolean jwtProviderEnabled,
        String jwtSecret,
        int accessTtlMinutes,
        int refreshTtlDays,
        boolean cookieSecure,
        String accessCookieName,
        String refreshCookieName,
        String bootstrapAdminPassword
) {
    public AuthProperties {
        if (accessTtlMinutes <= 0) {
            accessTtlMinutes = 15;
        }
        if (refreshTtlDays <= 0) {
            refreshTtlDays = 30;
        }
        if (accessCookieName == null || accessCookieName.isBlank()) {
            accessCookieName = "los_access_token";
        }
        if (refreshCookieName == null || refreshCookieName.isBlank()) {
            refreshCookieName = "los_refresh_token";
        }
    }

    @Override
    public String toString() {
        return "AuthProperties[jwtProviderEnabled=" + jwtProviderEnabled
                + ", accessTtlMinutes=" + accessTtlMinutes
                + ", refreshTtlDays=" + refreshTtlDays
                + ", cookieSecure=" + cookieSecure + "]";
    }
}
