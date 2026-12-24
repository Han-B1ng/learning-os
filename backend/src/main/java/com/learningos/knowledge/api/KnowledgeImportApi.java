package com.learningos.knowledge.api;

import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Public interface of the knowledge module for workspace Markdown / Obsidian vault import.
 */
public interface KnowledgeImportApi {

    record ExistingNode(UUID id, UUID parentId, String name, String description, boolean archived) {
    }

    record ExistingLink(UUID sourceNodeId, UUID targetNodeId) {
    }

    List<ExistingNode> listActiveNodes(UUID workspaceId);

    Set<ExistingLink> listExistingLinks(UUID workspaceId);

    KnowledgeNodeResponse createNode(UUID workspaceId, CreateKnowledgeNodeRequest request);

    KnowledgeNodeResponse appendDescription(UUID workspaceId, UUID nodeId, String content);

    boolean createLinkIfAbsent(UUID workspaceId, UUID sourceNodeId, UUID targetNodeId);
}
