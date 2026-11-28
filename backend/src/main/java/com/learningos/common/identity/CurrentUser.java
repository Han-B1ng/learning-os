package com.learningos.common.identity;

import java.util.UUID;

/**
 * Minimal authenticated user representation for service-layer authorization and workspace isolation.
 */
public record CurrentUser(
        UUID id,
        String email,
        String displayName
) {
}
