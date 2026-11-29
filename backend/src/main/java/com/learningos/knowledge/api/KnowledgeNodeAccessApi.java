package com.learningos.knowledge.api;

import java.util.UUID;

/**
 * Public interface of the knowledge module for verifying node membership in a workspace.
 */
public interface KnowledgeNodeAccessApi {

    /**
     * Verifies that {@code nodeId} exists in {@code workspaceId} and is not deleted;
     * throws {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    void requireActiveNodeInWorkspace(UUID nodeId, UUID workspaceId);

    /**
     * Returns {@code true} if {@code nodeId} exists in {@code workspaceId} and is not deleted.
     */
    boolean isActiveNodeInWorkspace(UUID nodeId, UUID workspaceId);
}
