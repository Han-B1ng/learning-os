package com.learningos.identity.controller;

import java.time.Clock;
import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class OwnerUnlockRateLimiter {
    private static final int MAX_FAILURES = 5;
    private static final int MAX_CLIENTS = 4096;
    private static final long WINDOW_SECONDS = Duration.ofMinutes(5).toSeconds();

    private final Clock clock;
    private final Map<String, Failures> failuresByClient = new LinkedHashMap<>();

    OwnerUnlockRateLimiter(Clock clock) {
        this.clock = clock;
    }

    synchronized long retryAfterSeconds(String clientAddress, boolean passcodeMatches) {
        long now = clock.instant().getEpochSecond();
        expireWindows(now);
        Failures failures = failuresByClient.get(clientAddress);
        if (failures != null && failures.count() >= MAX_FAILURES) {
            return failures.expiresAt() - now;
        }
        if (passcodeMatches) {
            failuresByClient.remove(clientAddress);
            return 0;
        }
        if (failures == null && failuresByClient.size() >= MAX_CLIENTS) {
            return failuresByClient.values().iterator().next().expiresAt() - now;
        }
        Failures updated = failures == null
                ? new Failures(1, now + WINDOW_SECONDS)
                : new Failures(failures.count() + 1, failures.expiresAt());
        failuresByClient.put(clientAddress, updated);
        return updated.count() >= MAX_FAILURES ? updated.expiresAt() - now : 0;
    }

    private void expireWindows(long now) {
        Iterator<Failures> windows = failuresByClient.values().iterator();
        while (windows.hasNext()) {
            if (windows.next().expiresAt() > now) {
                return;
            }
            windows.remove();
        }
    }

    private record Failures(int count, long expiresAt) {
    }
}
