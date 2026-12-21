package com.learningos.knowledge.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Bulk read of an authorized workspace's knowledge tree and links. */
public interface KnowledgeExportQueryApi {
    Snapshot loadKnowledge(UUID workspaceId);

    record Snapshot(List<Node> nodes, List<Link> links) {}

    record Node(UUID id, UUID parentId, String name, String description, boolean archived, Instant updatedAt) {}

    record Link(UUID source, UUID target) {}
}
