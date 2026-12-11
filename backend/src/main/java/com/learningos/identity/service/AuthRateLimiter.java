package com.learningos.identity.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * In-memory sliding-window brute-force limiter tracking both client IP and normalized email dimensions.
 */
public final class AuthRateLimiter {
    private static final int MAX_FAILURES = 5;
    private static final int MAX_KEYS = 8192;
    private static final long WINDOW_SECONDS = Duration.ofMinutes(5).toSeconds();

    private final Clock clock;
    private final Map<String, Failures> failuresByKey = new LinkedHashMap<>();

    public AuthRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized long checkBlockedSeconds(String ipAddress, String email) {
        long now = clock.instant().getEpochSecond();
        expireWindows(now);
        long ipBlocked = blockedForKey(ipKey(ipAddress), now);
        long emailBlocked = email != null && !email.isBlank() ? blockedForKey(emailKey(email), now) : 0L;
        return Math.max(ipBlocked, emailBlocked);
    }

    public synchronized long recordOutcome(String ipAddress, String email, boolean succeeded) {
        long now = clock.instant().getEpochSecond();
        expireWindows(now);
        String ipKey = ipKey(ipAddress);
        String emailKey = email != null && !email.isBlank() ? emailKey(email) : null;

        if (succeeded) {
            failuresByKey.remove(ipKey);
            if (emailKey != null) {
                failuresByKey.remove(emailKey);
            }
            return 0L;
        }

        long ipRetry = recordFailure(ipKey, now);
        long emailRetry = emailKey != null ? recordFailure(emailKey, now) : 0L;
        return Math.max(ipRetry, emailRetry);
    }

    private long blockedForKey(String key, long now) {
        Failures failures = failuresByKey.get(key);
        if (failures != null && failures.count() >= MAX_FAILURES) {
            return Math.max(1L, failures.expiresAt() - now);
        }
        return 0L;
    }

    private long recordFailure(String key, long now) {
        Failures existing = failuresByKey.get(key);
        if (existing != null && existing.count() >= MAX_FAILURES) {
            return Math.max(1L, existing.expiresAt() - now);
        }
        if (existing == null && failuresByKey.size() >= MAX_KEYS) {
            return Math.max(1L, failuresByKey.values().iterator().next().expiresAt() - now);
        }
        Failures updated = existing == null
                ? new Failures(1, now + WINDOW_SECONDS)
                : new Failures(existing.count() + 1, existing.expiresAt());
        failuresByKey.put(key, updated);
        return updated.count() >= MAX_FAILURES ? Math.max(1L, updated.expiresAt() - now) : 0L;
    }

    private void expireWindows(long now) {
        Iterator<Failures> it = failuresByKey.values().iterator();
        while (it.hasNext()) {
            if (it.next().expiresAt() > now) {
                return;
            }
            it.remove();
        }
    }

    private static String ipKey(String ipAddress) {
        String normalized = (ipAddress == null || ipAddress.isBlank()) ? "unknown" : ipAddress.trim();
        return "ip:" + normalized;
    }

    private static String emailKey(String email) {
        return "email:" + email.trim().toLowerCase(Locale.ROOT);
    }

    private record Failures(int count, long expiresAt) {
    }
}
