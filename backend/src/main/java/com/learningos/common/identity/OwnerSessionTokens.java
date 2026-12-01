package com.learningos.common.identity;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

final class OwnerSessionTokens {
    private static final String ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final SecretKeySpec key;
    private final UUID ownerId;
    private final Duration lifetime;
    private final Clock clock;

    OwnerSessionTokens(String secret, UUID ownerId, Duration lifetime, Clock clock) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
        this.ownerId = ownerId;
        this.lifetime = lifetime;
        this.clock = clock;
    }

    String issue() {
        Instant now = clock.instant();
        String payload = "v1." + now.getEpochSecond() + "." + now.plus(lifetime).getEpochSecond();
        return payload + "." + ENCODER.encodeToString(sign(payload));
    }

    boolean isValid(String token) {
        if (token == null || token.length() > 100) {
            return false;
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 4 || !"v1".equals(parts[0]) || parts[3].length() != 43) {
            return false;
        }
        try {
            long issuedAt = Long.parseLong(parts[1]);
            long expiresAt = Long.parseLong(parts[2]);
            long now = clock.instant().getEpochSecond();
            if (issuedAt < 0 || issuedAt > now || expiresAt <= now || expiresAt - issuedAt > lifetime.toSeconds()) {
                return false;
            }
            byte[] supplied = DECODER.decode(parts[3]);
            // Reject alternate Base64 spellings of the same signature.
            return ENCODER.encodeToString(supplied).equals(parts[3])
                    && MessageDigest.isEqual(sign(token.substring(0, token.lastIndexOf('.'))), supplied);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal((ownerId + ":" + payload).getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not sign owner session", ex);
        }
    }
}
