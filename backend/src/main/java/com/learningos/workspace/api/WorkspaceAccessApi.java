package com.learningos.workspace.api;

import java.util.UUID;

/**
 * Public interface of the workspace module for tenant ownership verification.
 */
public interface WorkspaceAccessApi {

    /**
     * Verifies that the workspace exists, is not deleted, and is owned by {@code userId}.
     * Throws {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise
     * to avoid leaking whether an inaccessible workspace exists.
     */
    void requireOwnedWorkspace(UUID workspaceId, UUID userId);
}
