package com.learningos.knowledge.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeBacklinkMapper;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import com.learningos.knowledge.vo.BacklinkNodeItem;
import com.learningos.knowledge.vo.BacklinkTaskItem;
import com.learningos.knowledge.vo.NodeBacklinksResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class KnowledgeBacklinkService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final KnowledgeBacklinkMapper knowledgeBacklinkMapper;

    public KnowledgeBacklinkService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeMapper knowledgeNodeMapper,
            KnowledgeBacklinkMapper knowledgeBacklinkMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.knowledgeBacklinkMapper = knowledgeBacklinkMapper;
    }

    public NodeBacklinksResponse getBacklinks(UUID workspaceId, UUID nodeId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        KnowledgeNodeEntity node = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (node == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }

        List<BacklinkNodeItem> linkedNodes = knowledgeBacklinkMapper.findLinkedNodes(workspaceId, nodeId).stream()
                .map(row -> new BacklinkNodeItem(row.getId(), row.getName(), row.getIcon(), "knowledge_link", row.getLinkId()))
                .toList();

        List<BacklinkTaskItem> linkedTasks = knowledgeBacklinkMapper.findLinkedTasks(workspaceId, nodeId).stream()
                .map(row -> new BacklinkTaskItem(
                        row.getId(),
                        row.getIdentifier(),
                        row.getTitle(),
                        row.getNodeId(),
                        row.getStatusId(),
                        row.getPriority(),
                        "task_knowledge_link"
                ))
                .toList();

        List<BacklinkNodeItem> mentionedByNodes = knowledgeBacklinkMapper
                .findNodesMentioning(workspaceId, nodeId, node.getName()).stream()
                .map(row -> new BacklinkNodeItem(row.getId(), row.getName(), row.getIcon(), "mention", null))
                .toList();

        List<BacklinkTaskItem> mentionedByTasks = knowledgeBacklinkMapper
                .findTasksMentioning(workspaceId, node.getName()).stream()
                .map(row -> new BacklinkTaskItem(
                        row.getId(),
                        row.getIdentifier(),
                        row.getTitle(),
                        row.getNodeId(),
                        row.getStatusId(),
                        row.getPriority(),
                        "mention"
                ))
                .toList();

        return new NodeBacklinksResponse(
                node.getId(),
                node.getName(),
                linkedNodes,
                linkedTasks,
                mentionedByNodes,
                mentionedByTasks
        );
    }
}
