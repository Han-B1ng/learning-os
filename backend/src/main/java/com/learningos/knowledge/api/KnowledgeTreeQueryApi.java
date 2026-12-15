package com.learningos.knowledge.api;

import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;

import java.util.List;
import java.util.UUID;

/**
 * Public read-only interface of the knowledge module for loading a workspace knowledge tree.
 */
public interface KnowledgeTreeQueryApi {

    List<KnowledgeTreeNodeResponse> getTree(UUID workspaceId, boolean includeArchived);
}
