package com.learningos.knowledge.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.dto.CreateKnowledgeLinkRequest;
import com.learningos.knowledge.entity.KnowledgeLinkEntity;
import com.learningos.knowledge.mapper.KnowledgeLinkMapper;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import com.learningos.knowledge.vo.KnowledgeLinkResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class KnowledgeLinkService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeMapper knowledgeNodeMapper;
    private final KnowledgeLinkMapper knowledgeLinkMapper;
    private final ActivityLogApi activityLogApi;
    private final UuidV7IdentifierGenerator ids;

    public KnowledgeLinkService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeMapper knowledgeNodeMapper,
            KnowledgeLinkMapper knowledgeLinkMapper,
            ActivityLogApi activityLogApi,
            UuidV7IdentifierGenerator ids
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
        this.knowledgeLinkMapper = knowledgeLinkMapper;
        this.activityLogApi = activityLogApi;
        this.ids = ids;
    }

    @Transactional
    public KnowledgeLinkResponse createLink(UUID workspaceId, CreateKnowledgeLinkRequest request) {
        KnowledgeLinkResponse link = createLinkIfAbsent(workspaceId, request);
        if (link == null) {
            throw new DuplicateKeyException("Knowledge link already exists");
        }
        return link;
    }

    @Transactional
    public KnowledgeLinkResponse createLinkIfAbsent(UUID workspaceId, CreateKnowledgeLinkRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        if (request.sourceNodeId().equals(request.targetNodeId())) {
            throw new ConflictException("Knowledge node cannot link to itself");
        }
        if (knowledgeNodeMapper.findActiveByIdAndWorkspace(request.sourceNodeId(), workspaceId) == null
                || knowledgeNodeMapper.findActiveByIdAndWorkspace(request.targetNodeId(), workspaceId) == null) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }

        KnowledgeLinkEntity entity = new KnowledgeLinkEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setSourceNodeId(request.sourceNodeId());
        entity.setTargetNodeId(request.targetNodeId());
        entity.setId(ids.generateUuid());
        entity.setCreatedAt(Instant.now());
        if (knowledgeLinkMapper.insertIfAbsent(entity) == 0) {
            return null;
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_link.created",
                "knowledge_link",
                entity.getId(),
                Map.of(
                        "sourceNodeId", entity.getSourceNodeId().toString(),
                        "targetNodeId", entity.getTargetNodeId().toString()
                )
        );
        return toResponse(entity);
    }

    public List<KnowledgeLinkResponse> listNodeLinks(UUID workspaceId, UUID nodeId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        if (knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId) == null) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }
        return knowledgeLinkMapper.findActiveBidirectionalLinks(workspaceId, nodeId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteLink(UUID workspaceId, UUID linkId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        KnowledgeLinkEntity existing = knowledgeLinkMapper.findByIdAndWorkspace(linkId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge link not found");
        }
        knowledgeLinkMapper.deleteByIdAndWorkspace(linkId, workspaceId);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_link.deleted",
                "knowledge_link",
                linkId,
                Map.of(
                        "sourceNodeId", existing.getSourceNodeId().toString(),
                        "targetNodeId", existing.getTargetNodeId().toString()
                )
        );
    }

    private KnowledgeLinkResponse toResponse(KnowledgeLinkEntity entity) {
        return new KnowledgeLinkResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getSourceNodeId(),
                entity.getTargetNodeId(),
                entity.getCreatedAt()
        );
    }
}
