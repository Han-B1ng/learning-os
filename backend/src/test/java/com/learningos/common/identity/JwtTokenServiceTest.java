package com.learningos.common.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String SECRET = "unit-test-jwt-signing-secret-with-at-least-32-chars";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void rejectsWeakSecret() {
        assertThatThrownBy(() -> new JwtTokenService("short", Duration.ofMinutes(15), Clock.systemUTC(), MAPPER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void signsAndVerifiesHs256ClaimsAndRejectsTamperedOrExpiredTokens() {
        Instant issuedAt = Instant.parse("2026-12-11T00:00:00Z");
        Clock clock = Clock.fixed(issuedAt, ZoneOffset.UTC);
        JwtTokenService signer = new JwtTokenService(SECRET, Duration.ofMinutes(15), clock, MAPPER);

        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        JwtTokenService.IssuedAccessToken issued = signer.issueAccessToken(
                userId, "alice@learningos.local", "Alice", "admin", 3L, sessionId);

        assertThat(issued.token().split("\\.")).hasSize(3);
        assertThat(issued.expiresAt()).isEqualTo(issuedAt.plus(Duration.ofMinutes(15)));

        Optional<JwtTokenService.AccessClaims> parsed = signer.verifyAccessToken(issued.token());
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(userId);
        assertThat(parsed.get().email()).isEqualTo("alice@learningos.local");
        assertThat(parsed.get().displayName()).isEqualTo("Alice");
        assertThat(parsed.get().role()).isEqualTo("admin");
        assertThat(parsed.get().tokenVersion()).isEqualTo(3L);
        assertThat(parsed.get().sessionId()).isEqualTo(sessionId);

        // Tampered signature rejected
        int sigIdx = issued.token().lastIndexOf('.') + 1;
        char flipped = issued.token().charAt(sigIdx) == 'A' ? 'B' : 'A';
        String tampered = issued.token().substring(0, sigIdx) + flipped + issued.token().substring(sigIdx + 1);
        assertThat(signer.verifyAccessToken(tampered)).isEmpty();

        // Expired token rejected
        JwtTokenService afterExpiry = new JwtTokenService(
                SECRET, Duration.ofMinutes(15), Clock.fixed(issuedAt.plus(Duration.ofMinutes(15)), ZoneOffset.UTC), MAPPER);
        assertThat(afterExpiry.verifyAccessToken(issued.token())).isEmpty();
    }
}
