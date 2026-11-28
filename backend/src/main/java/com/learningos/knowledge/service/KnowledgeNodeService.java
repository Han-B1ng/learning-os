package com.learningos.knowledge.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.dto.UpdateKnowledgeNodeRequest;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class KnowledgeNodeService implements KnowledgeNodeAccessApi {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeMapper knowledgeNodeMapper;

    public KnowledgeNodeService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeMapper knowledgeNodeMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeMapper = knowledgeNodeMapper;
    }

    @Transactional
    public KnowledgeNodeResponse createNode(UUID workspaceId, CreateKnowledgeNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        if (request.parentId() != null) {
            KnowledgeNodeEntity parent = knowledgeNodeMapper.findActiveByIdAndWorkspace(request.parentId(), workspaceId);
            if (parent == null) {
                throw new ResourceNotFoundException("Parent knowledge node not found in workspace");
            }
        }

        KnowledgeNodeEntity entity = new KnowledgeNodeEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setParentId(request.parentId());
        entity.setName(request.name().trim());
        entity.setDescription(request.description());
        entity.setIcon(request.icon());
        entity.setSort(request.sort() != null ? request.sort() : 0);
        entity.setVersion(0L);
        knowledgeNodeMapper.insert(entity);

        return toNodeResponse(entity);
    }

    public List<KnowledgeTreeNodeResponse> getTree(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<KnowledgeNodeEntity> nodes = knowledgeNodeMapper.findActiveByWorkspaceOrdered(workspaceId);
        Map<UUID, List<KnowledgeNodeEntity>> childrenByParent = new LinkedHashMap<>();
        List<KnowledgeNodeEntity> roots = new ArrayList<>();

        for (KnowledgeNodeEntity node : nodes) {
            if (node.getParentId() == null) {
                roots.add(node);
            } else {
                childrenByParent.computeIfAbsent(node.getParentId(), k -> new ArrayList<>()).add(node);
            }
        }

        return roots.stream()
                .map(root -> buildTreeNode(root, childrenByParent))
                .toList();
    }

    @Transactional
    public KnowledgeNodeResponse updateNode(UUID workspaceId, UUID nodeId, UpdateKnowledgeNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        KnowledgeNodeEntity existing = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }

        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Knowledge node name must not be blank");
            }
            existing.setName(trimmed);
        }
        if (request.description() != null) {
            existing.setDescription(request.description());
        }
        if (request.icon() != null) {
            existing.setIcon(request.icon());
        }
        if (request.sort() != null) {
            existing.setSort(request.sort());
        }

        int updatedRows = knowledgeNodeMapper.updateById(existing);
        if (updatedRows == 0) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        KnowledgeNodeEntity refreshed = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(refreshed != null ? refreshed : existing);
    }

    @Transactional
    public KnowledgeNodeResponse moveNode(UUID workspaceId, UUID nodeId, MoveKnowledgeNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        // DEC-030: Acquire workspace-scoped transaction advisory lock before cycle check and update.
        // Lock key combines the UUID's 64-bit MSB and LSB via XOR into a deterministic signed 64-bit PostgreSQL lock key.
        long workspaceLockKey = computeWorkspaceLockKey(workspaceId);
        knowledgeNodeMapper.acquireWorkspaceMoveLock(workspaceLockKey);

        KnowledgeNodeEntity existing = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }

        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        UUID targetParentId = request.parentId();
        if (targetParentId != null) {
            KnowledgeNodeEntity targetParent = knowledgeNodeMapper.findActiveByIdAndWorkspace(targetParentId, workspaceId);
            if (targetParent == null) {
                throw new ResourceNotFoundException("Target parent knowledge node not found in workspace");
            }
            if (knowledgeNodeMapper.isDescendantOrSelf(workspaceId, nodeId, targetParentId)) {
                throw new ConflictException("Cannot move a node into itself or its descendant");
            }
        }

        int targetSort = request.sort() != null ? request.sort() : existing.getSort();
        int updatedRows = knowledgeNodeMapper.moveNodeAtomic(
                nodeId,
                workspaceId,
                targetParentId,
                targetSort,
                request.version(),
                Instant.now()
        );
        if (updatedRows == 0) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        KnowledgeNodeEntity refreshed = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(refreshed);
    }

    @Override
    public void requireActiveNodeInWorkspace(UUID nodeId, UUID workspaceId) {
        KnowledgeNodeEntity node = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (node == null) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }
    }

    static long computeWorkspaceLockKey(UUID workspaceId) {
        return workspaceId.getMostSignificantBits() ^ workspaceId.getLeastSignificantBits();
    }

    private KnowledgeTreeNodeResponse buildTreeNode(
            KnowledgeNodeEntity node,
            Map<UUID, List<KnowledgeNodeEntity>> childrenByParent
    ) {
        List<KnowledgeNodeEntity> childEntities = childrenByParent.getOrDefault(node.getId(), List.of());
        List<KnowledgeTreeNodeResponse> children = childEntities.stream()
                .map(child -> buildTreeNode(child, childrenByParent))
                .toList();
        return new KnowledgeTreeNodeResponse(
                node.getId(),
                node.getWorkspaceId(),
                node.getParentId(),
                node.getName(),
                node.getDescription(),
                node.getIcon(),
                node.getSort(),
                node.getVersion(),
                node.getCreatedAt(),
                node.getUpdatedAt(),
                children
        );
    }

    private KnowledgeNodeResponse toNodeResponse(KnowledgeNodeEntity entity) {
        return new KnowledgeNodeResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getParentId(),
                entity.getName(),
                entity.getDescription(),
                entity.getIcon(),
                entity.getSort(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
