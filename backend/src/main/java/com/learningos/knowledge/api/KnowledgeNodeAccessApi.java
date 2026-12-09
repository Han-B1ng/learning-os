package com.learningos.knowledge.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Public interface of the knowledge module for verifying node membership in a workspace
 * and resolving ancestor / governed-subtree relationships.
 */
public interface KnowledgeNodeAccessApi {

    record NodeAncestor(UUID id, String name) {
    }

    /**
     * Verifies that {@code nodeId} exists in {@code workspaceId} and is not deleted;
     * throws {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    void requireActiveNodeInWorkspace(UUID nodeId, UUID workspaceId);

    /**
     * Returns {@code true} if {@code nodeId} exists in {@code workspaceId} and is not deleted.
     */
    boolean isActiveNodeInWorkspace(UUID nodeId, UUID workspaceId);

    /**
     * Batch-loads active (non-deleted) knowledge node names in {@code workspaceId} keyed by node ID.
     */
    Map<UUID, String> findActiveNodeNamesByIds(UUID workspaceId, Collection<UUID> nodeIds);

    /**
     * Returns the ancestor chain ordered from {@code nodeId} up to the root:
     * {@code [nodeId, parentId, ..., rootId]}.
     * Throws {@link com.learningos.common.web.ResourceNotFoundException} if {@code nodeId} is not in {@code workspaceId}.
     */
    List<NodeAncestor> findAncestorChain(UUID workspaceId, UUID nodeId);

    /**
     * Returns all node IDs in the subtree rooted at {@code rootNodeId} (including {@code rootNodeId} itself)
     * that are directly governed by {@code rootNodeId}'s scope, stopping descent at any proper descendant
     * whose ID is present in {@code overridingScopeNodeIds}. Includes archived and trashed nodes so
     * status migrations never leave orphaned foreign keys.
     */
    List<UUID> findDirectlyGovernedSubtreeNodeIds(
            UUID workspaceId,
            UUID rootNodeId,
            Set<UUID> overridingScopeNodeIds
    );
}
