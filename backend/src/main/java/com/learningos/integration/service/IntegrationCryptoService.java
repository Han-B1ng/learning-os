package com.learningos.integration.service;

import com.learningos.common.web.ConflictException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption helper for external integration credentials.
 * Uses a 256-bit key derived from {@code learningos.integration.encryption-key} with a random 12-byte IV per write.
 */
@Service
public class IntegrationCryptoService {

    private static final String PREFIX = "v1:";
    private static final int IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKeySpec secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public IntegrationCryptoService(
            @Value("${learningos.integration.encryption-key:}") String rawEncryptionKey
    ) {
        if (rawEncryptionKey == null || rawEncryptionKey.isBlank()) {
            this.secretKey = null;
        } else {
            this.secretKey = deriveAes256Key(rawEncryptionKey.trim());
        }
    }

    public boolean isEncryptionAvailable() {
        return secretKey != null;
    }

    public String encrypt(String plaintext) {
        if (secretKey == null) {
            throw new ConflictException(
                    "Integration encryption key is not configured on this server (set INTEGRATION_ENCRYPTION_KEY)");
        }
        if (plaintext == null || plaintext.isBlank()) {
            throw new IllegalArgumentException("Credential must not be blank");
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to encrypt integration credentials", ex);
        }
    }

    public String decrypt(String encrypted) {
        if (secretKey == null) {
            throw new ConflictException(
                    "Integration encryption key is not configured on this server (set INTEGRATION_ENCRYPTION_KEY)");
        }
        if (encrypted == null || !encrypted.startsWith(PREFIX)) {
            throw new IllegalStateException("Stored integration credentials have an unsupported format");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted.substring(PREFIX.length()));
            if (combined.length <= IV_LENGTH_BYTES) {
                throw new IllegalStateException("Stored integration credentials are corrupted");
            }
            byte[] iv = new byte[IV_LENGTH_BYTES];
            byte[] ciphertext = new byte[combined.length - IV_LENGTH_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(combined, IV_LENGTH_BYTES, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plaintext = cipher.doFinal(ciphertext);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Failed to decrypt integration credentials", ex);
        }
    }

    public String maskToken(String token) {
        if (token == null || token.isBlank()) {
            return "••••";
        }
        String trimmed = token.trim();
        String suffix = trimmed.length() >= 4
                ? trimmed.substring(trimmed.length() - 4)
                : "";
        if (trimmed.startsWith("ntn_") && trimmed.length() > 8) {
            return "ntn_••••" + suffix;
        }
        if (trimmed.startsWith("secret_") && trimmed.length() > 11) {
            return "secret_••••" + suffix;
        }
        return "••••" + suffix;
    }

    private static SecretKeySpec deriveAes256Key(String rawKey) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = sha256.digest(rawKey.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
