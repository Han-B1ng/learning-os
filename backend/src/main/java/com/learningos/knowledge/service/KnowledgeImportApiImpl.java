package com.learningos.knowledge.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.learningos.knowledge.api.KnowledgeImportApi;
import com.learningos.knowledge.dto.CreateKnowledgeLinkRequest;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.entity.KnowledgeLinkEntity;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeLinkMapper;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class KnowledgeImportApiImpl implements KnowledgeImportApi {

    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final KnowledgeLinkMapper knowledgeLinkMapper;
    private final KnowledgeNodeService knowledgeNodeService;
    private final KnowledgeLinkService knowledgeLinkService;

    public KnowledgeImportApiImpl(
            KnowledgeNodeMapper knowledgeNodeMapper,
            KnowledgeLinkMapper knowledgeLinkMapper,
            KnowledgeNodeService knowledgeNodeService,
            KnowledgeLinkService knowledgeLinkService
    ) {
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.knowledgeLinkMapper = knowledgeLinkMapper;
        this.knowledgeNodeService = knowledgeNodeService;
        this.knowledgeLinkService = knowledgeLinkService;
    }

    @Override
    public List<ExistingNode> listActiveNodes(UUID workspaceId) {
        return knowledgeNodeMapper.selectList(Wrappers.lambdaQuery(KnowledgeNodeEntity.class)
                        .eq(KnowledgeNodeEntity::getWorkspaceId, workspaceId)
                        .isNull(KnowledgeNodeEntity::getDeletedAt)
                        .orderByAsc(KnowledgeNodeEntity::getSort, KnowledgeNodeEntity::getId))
                .stream()
                .map(n -> new ExistingNode(
                        n.getId(),
                        n.getParentId(),
                        n.getName(),
                        n.getDescription(),
                        n.getArchivedAt() != null
                ))
                .toList();
    }

    @Override
    public Set<ExistingLink> listExistingLinks(UUID workspaceId) {
        return knowledgeLinkMapper.selectList(Wrappers.lambdaQuery(KnowledgeLinkEntity.class)
                        .eq(KnowledgeLinkEntity::getWorkspaceId, workspaceId))
                .stream()
                .map(l -> new ExistingLink(l.getSourceNodeId(), l.getTargetNodeId()))
                .collect(Collectors.toSet());
    }

    @Override
    public KnowledgeNodeResponse createNode(UUID workspaceId, CreateKnowledgeNodeRequest request) {
        return knowledgeNodeService.createNode(workspaceId, request);
    }

    @Override
    public KnowledgeNodeResponse appendDescription(UUID workspaceId, UUID nodeId, String content) {
        return knowledgeNodeService.appendDescription(workspaceId, nodeId, content);
    }

    @Override
    public boolean createLinkIfAbsent(UUID workspaceId, UUID sourceNodeId, UUID targetNodeId) {
        return knowledgeLinkService.createLinkIfAbsent(
                workspaceId,
                new CreateKnowledgeLinkRequest(sourceNodeId, targetNodeId)
        ) != null;
    }
}
