package com.learningos.common.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.UUID;

@ConfigurationProperties(prefix = "learningos.dev-identity")
public record FixedTestIdentityProperties(
        boolean enabled,
        UUID userId,
        String email,
        String displayName
) {
}
