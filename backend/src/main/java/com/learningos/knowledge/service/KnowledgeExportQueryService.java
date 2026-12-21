package com.learningos.knowledge.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.learningos.knowledge.api.KnowledgeExportQueryApi;
import com.learningos.knowledge.entity.KnowledgeLinkEntity;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeLinkMapper;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class KnowledgeExportQueryService implements KnowledgeExportQueryApi {

    private final KnowledgeNodeMapper nodes;
    private final KnowledgeLinkMapper links;

    public KnowledgeExportQueryService(KnowledgeNodeMapper nodes, KnowledgeLinkMapper links) {
        this.nodes = nodes;
        this.links = links;
    }

    @Override
    public Snapshot loadKnowledge(UUID workspaceId) {
        var nodeRows = nodes.selectList(Wrappers.lambdaQuery(KnowledgeNodeEntity.class)
                .eq(KnowledgeNodeEntity::getWorkspaceId, workspaceId)
                .isNull(KnowledgeNodeEntity::getDeletedAt)
                .orderByAsc(KnowledgeNodeEntity::getSort, KnowledgeNodeEntity::getId));
        var linkRows = links.selectList(Wrappers.lambdaQuery(KnowledgeLinkEntity.class)
                .eq(KnowledgeLinkEntity::getWorkspaceId, workspaceId)
                .orderByAsc(KnowledgeLinkEntity::getCreatedAt, KnowledgeLinkEntity::getId));
        return new Snapshot(
                nodeRows.stream().map(n -> new Node(n.getId(), n.getParentId(), n.getName(),
                        n.getDescription(), n.getArchivedAt() != null, n.getUpdatedAt())).toList(),
                linkRows.stream().map(l -> new Link(l.getSourceNodeId(), l.getTargetNodeId())).toList());
    }
}
