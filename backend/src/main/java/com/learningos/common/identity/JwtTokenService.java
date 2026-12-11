package com.learningos.common.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Pure JDK RFC 7519 HS256 JWT signer and verifier using constant-time HMAC-SHA256 verification.
 */
public class JwtTokenService {

    private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final String ENCODED_HEADER = Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(HEADER_JSON.getBytes(StandardCharsets.UTF_8));
    private static final long CLOCK_SKEW_SECONDS = 30L;

    private final byte[] signingKey;
    private final Duration accessTtl;
    private final Clock clock;
    private final ObjectMapper objectMapper;

    public JwtTokenService(String secret, Duration accessTtl, Clock clock, ObjectMapper objectMapper) {
        if (secret == null || secret.isBlank() || secret.length() < 32) {
            throw new IllegalArgumentException("JWT signing secret must contain at least 32 characters");
        }
        if (accessTtl == null || accessTtl.isZero() || accessTtl.isNegative()) {
            throw new IllegalArgumentException("JWT access TTL must be positive");
        }
        this.signingKey = secret.getBytes(StandardCharsets.UTF_8);
        this.accessTtl = accessTtl;
        this.clock = clock;
        this.objectMapper = objectMapper;
    }

    public record AccessClaims(
            UUID userId,
            String email,
            String displayName,
            String role,
            long tokenVersion,
            UUID sessionId,
            Instant issuedAt,
            Instant expiresAt
    ) {
    }

    public record IssuedAccessToken(String token, Instant expiresAt) {
    }

    public IssuedAccessToken issueAccessToken(
            UUID userId,
            String email,
            String displayName,
            String role,
            long tokenVersion,
            UUID sessionId
    ) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(accessTtl);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", userId.toString());
        payload.put("email", email);
        payload.put("name", displayName);
        payload.put("role", role);
        payload.put("ver", tokenVersion);
        if (sessionId != null) {
            payload.put("sid", sessionId.toString());
        }
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", expiresAt.getEpochSecond());

        try {
            byte[] payloadBytes = objectMapper.writeValueAsBytes(payload);
            String encodedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes);
            String signingInput = ENCODED_HEADER + "." + encodedPayload;
            String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(hmacSha256(signingInput));
            return new IssuedAccessToken(signingInput + "." + signature, expiresAt);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign JWT", ex);
        }
    }

    public Optional<AccessClaims> verifyAccessToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        if (parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            return Optional.empty();
        }

        try {
            byte[] headerBytes = Base64.getUrlDecoder().decode(parts[0]);
            JsonNode headerNode = objectMapper.readTree(headerBytes);
            if (!"HS256".equals(headerNode.path("alg").asText())
                    || !"JWT".equals(headerNode.path("typ").asText())) {
                return Optional.empty();
            }

            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = hmacSha256(signingInput);
            byte[] actualSig = Base64.getUrlDecoder().decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, actualSig)) {
                return Optional.empty();
            }

            byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
            JsonNode payload = objectMapper.readTree(payloadBytes);

            String sub = payload.path("sub").asText(null);
            String email = payload.path("email").asText(null);
            String name = payload.path("name").asText(null);
            String role = payload.path("role").asText("user");
            if (sub == null || email == null || name == null
                    || !payload.has("ver") || !payload.has("iat") || !payload.has("exp")) {
                return Optional.empty();
            }

            long ver = payload.get("ver").asLong(-1);
            long iat = payload.get("iat").asLong(-1);
            long exp = payload.get("exp").asLong(-1);
            if (ver < 0 || iat < 0 || exp <= iat) {
                return Optional.empty();
            }

            long nowSec = clock.instant().getEpochSecond();
            if (nowSec >= exp || iat > nowSec + CLOCK_SKEW_SECONDS) {
                return Optional.empty();
            }

            UUID userId = UUID.fromString(sub);
            UUID sessionId = null;
            if (payload.hasNonNull("sid")) {
                sessionId = UUID.fromString(payload.get("sid").asText());
            }

            return Optional.of(new AccessClaims(
                    userId,
                    email,
                    name,
                    role,
                    ver,
                    sessionId,
                    Instant.ofEpochSecond(iat),
                    Instant.ofEpochSecond(exp)
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private byte[] hmacSha256(String input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 is unavailable", ex);
        }
    }
}
