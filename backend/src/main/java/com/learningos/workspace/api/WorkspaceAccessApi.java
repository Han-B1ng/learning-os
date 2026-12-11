package com.learningos.workspace.api;

import java.util.UUID;

/**
 * Public interface of the workspace module for tenant ownership verification and atomic task number allocation.
 */
public interface WorkspaceAccessApi {

    record AllocatedTaskNumber(String issuePrefix, long taskNumber) {
        public String identifier() {
            return issuePrefix + "-" + taskNumber;
        }
    }

    /**
     * Verifies that the workspace exists, is not deleted, and is owned by {@code userId}.
     * Throws {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    void requireOwnedWorkspace(UUID workspaceId, UUID userId);

    /**
     * Atomically allocates the next monotonically increasing task number within the workspace.
     * Must be called inside the caller's active transaction.
     */
    AllocatedTaskNumber allocateNextTaskNumber(UUID workspaceId);

    /**
     * Creates a default personal learning workspace (with default workflow statuses and templates)
     * for a newly registered user within the caller's active transaction.
     */
    UUID createDefaultPersonalWorkspace(UUID ownerUserId);
}
