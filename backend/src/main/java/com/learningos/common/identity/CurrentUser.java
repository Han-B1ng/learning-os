package com.learningos.common.identity;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.UUID;

/**
 * Minimal authenticated user representation for service-layer authorization and workspace isolation.
 */
public record CurrentUser(
        UUID id,
        String email,
        String displayName,
        String systemRole
) {
    public CurrentUser {
        if (systemRole == null || systemRole.isBlank()) {
            systemRole = "user";
        }
    }

    public CurrentUser(UUID id, String email, String displayName) {
        this(id, email, displayName, "user");
    }

    @JsonIgnore
    public boolean isAdmin() {
        return "admin".equals(systemRole);
    }
}
