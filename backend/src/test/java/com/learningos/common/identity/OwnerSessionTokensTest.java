package com.learningos.common.identity;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OwnerSessionTokensTest {
    private static final String SECRET = "sample-signing-secret-for-tests-only";
    private static final UUID OWNER_ID = UUID.fromString("01900000-0000-7000-8000-000000000002");

    @Test
    void startupRejectsWeakPasscodeAndWeakSecret() {
        ApplicationContextRunner context = new ApplicationContextRunner()
                .withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("prod"))
                .withUserConfiguration(OwnerSessionCurrentUserProvider.class)
                .withPropertyValues(
                        "learningos.owner-auth.enabled=true",
                        "learningos.owner-auth.passcode=sample-passcode-for-tests",
                        "learningos.owner-auth.session-secret=" + SECRET,
                        "learningos.owner-auth.cookie-name=los_session",
                        "learningos.owner-auth.cookie-secure=true",
                        "learningos.owner-auth.ttl-days=30",
                        "learningos.owner-auth.user-id=" + OWNER_ID,
                        "learningos.owner-auth.email=owner@learningos.local",
                        "learningos.owner-auth.display-name=Test Owner"
                );
        context.withPropertyValues("learningos.owner-auth.passcode=too-short")
                .run(result -> assertThat(result).hasFailed());
        context.withPropertyValues("learningos.owner-auth.session-secret=too-short")
                .run(result -> assertThat(result).hasFailed());
        context.run(result -> assertThat(result).hasSingleBean(OwnerSessionCurrentUserProvider.class));
    }

    @Test
    void tokenAuthenticatesAcrossInstancesOnlyWhileValidAndForTheSameOwner() {
        Instant issuedAt = Instant.parse("2026-12-01T12:00:00Z");
        Duration ttl = Duration.ofDays(30);
        Clock initial = Clock.fixed(issuedAt, ZoneOffset.UTC);
        Clock expired = Clock.fixed(issuedAt.plus(ttl), ZoneOffset.UTC);
        Clock earlier = Clock.fixed(issuedAt.minusSeconds(1), ZoneOffset.UTC);

        String token = new OwnerSessionTokens(SECRET, OWNER_ID, ttl, initial).issue();
        OwnerSessionTokens valid = new OwnerSessionTokens(SECRET, OWNER_ID, ttl, initial);

        assertThat(valid.isValid(token)).isTrue();
        int signatureStart = token.lastIndexOf('.') + 1;
        char differentCharacter = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, signatureStart) + differentCharacter + token.substring(signatureStart + 1);
        assertThat(valid.isValid(tampered)).isFalse();
        assertThat(new OwnerSessionTokens(SECRET, OWNER_ID, ttl, expired).isValid(token)).isFalse();
        assertThat(new OwnerSessionTokens(SECRET, OWNER_ID, ttl, earlier).isValid(token)).isFalse();
        assertThat(new OwnerSessionTokens(SECRET, UUID.randomUUID(), ttl, initial).isValid(token)).isFalse();
    }
}
