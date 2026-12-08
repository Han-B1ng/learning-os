package com.learningos.knowledge.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.activity.dto.CreateCommentRequest;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.dto.NodeVersionRequest;
import com.learningos.knowledge.dto.RestoreKnowledgeNodeRequest;
import com.learningos.knowledge.dto.UpdateKnowledgeNodeRequest;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.task.api.TaskNodeCascadeApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class KnowledgeNodeService implements KnowledgeNodeAccessApi {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final TaskNodeCascadeApi taskNodeCascadeApi;
    private final ActivityLogApi activityLogApi;
    private final KnowledgeNodeMapper knowledgeNodeMapper;

    public KnowledgeNodeService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            TaskNodeCascadeApi taskNodeCascadeApi,
            ActivityLogApi activityLogApi,
            KnowledgeNodeMapper knowledgeNodeMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.taskNodeCascadeApi = taskNodeCascadeApi;
        this.activityLogApi = activityLogApi;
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
            if (parent.getArchivedAt() != null) {
                throw new ConflictException("Cannot create a child node under an archived knowledge node");
            }
        }

        KnowledgeNodeEntity entity = new KnowledgeNodeEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setParentId(request.parentId());
        entity.setName(request.name().trim());
        entity.setDescription(request.description());
        entity.setIcon(request.icon());
        entity.setSort(request.sort() != null ? request.sort() : 0);
        entity.setIsFavorite(false);
        entity.setVersion(0L);
        knowledgeNodeMapper.insert(entity);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("name", entity.getName());
        if (entity.getParentId() != null) {
            summary.put("parentId", entity.getParentId().toString());
        }
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "knowledge_node.created", "knowledge_node", entity.getId(), summary);

        return toNodeResponse(entity);
    }

    public List<KnowledgeTreeNodeResponse> getTree(UUID workspaceId) {
        return getTree(workspaceId, false);
    }

    public List<KnowledgeTreeNodeResponse> getTree(UUID workspaceId, boolean includeArchived) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<KnowledgeNodeEntity> nodes = includeArchived
                ? knowledgeNodeMapper.findActiveByWorkspaceOrdered(workspaceId)
                : knowledgeNodeMapper.findUnarchivedByWorkspaceOrdered(workspaceId);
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
    public ActivityLogResponse addComment(UUID workspaceId, UUID nodeId, String body) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        String trimmedBody = CreateCommentRequest.normalizeBody(body);
        String name = knowledgeNodeMapper.findActiveNodeNameForShare(nodeId, workspaceId);
        if (name == null) {
            throw new ResourceNotFoundException("Active knowledge node not found");
        }
        return activityLogApi.recordActivityReturning(
                workspaceId, user.id(), "knowledge_node.commented", "knowledge_node", nodeId,
                Map.of("name", name, "body", trimmedBody)
        );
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

        String name = existing.getName();
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Knowledge node name must not be blank");
            }
            name = trimmed;
        }
        String description = request.description() != null ? request.description() : existing.getDescription();
        String icon = request.icon() != null ? request.icon() : existing.getIcon();
        int sort = request.sort() != null ? request.sort() : (existing.getSort() != null ? existing.getSort() : 0);
        boolean isFavorite = request.isFavorite() != null
                ? request.isFavorite()
                : Boolean.TRUE.equals(existing.getIsFavorite());
        Double pinnedX = Boolean.TRUE.equals(request.clearPin())
                ? null
                : (request.pinnedX() != null ? request.pinnedX() : existing.getPinnedX());
        Double pinnedY = Boolean.TRUE.equals(request.clearPin())
                ? null
                : (request.pinnedY() != null ? request.pinnedY() : existing.getPinnedY());

        int updatedRows = knowledgeNodeMapper.updateNodeFieldsAtomic(
                nodeId, workspaceId, name, description, icon, sort, isFavorite, pinnedX, pinnedY,
                request.version(), Instant.now()
        );
        if (updatedRows == 0) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        KnowledgeNodeEntity refreshed = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        KnowledgeNodeEntity result = refreshed != null ? refreshed : existing;
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "knowledge_node.updated", "knowledge_node", nodeId,
                Map.of("name", result.getName()));
        return toNodeResponse(result);
    }

    @Transactional
    public KnowledgeNodeResponse moveNode(UUID workspaceId, UUID nodeId, MoveKnowledgeNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        // DEC-030: Acquire workspace-scoped transaction advisory lock before cycle check and update.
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
            if (targetParent.getArchivedAt() != null) {
                throw new ConflictException("Cannot move a node under an archived knowledge node");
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

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("parentId", targetParentId != null ? targetParentId.toString() : null);
        summary.put("sort", targetSort);
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "knowledge_node.moved", "knowledge_node", nodeId, summary);

        KnowledgeNodeEntity refreshed = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(refreshed);
    }

    @Transactional
    public KnowledgeNodeResponse archiveNode(UUID workspaceId, UUID nodeId, NodeVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        knowledgeNodeMapper.acquireWorkspaceMoveLock(computeWorkspaceLockKey(workspaceId));

        KnowledgeNodeEntity existing = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }
        if (existing.getArchivedAt() != null) {
            return toNodeResponse(existing);
        }

        List<UUID> subtreeNodeIds = knowledgeNodeMapper.findUnarchivedSubtreeNodeIds(workspaceId, nodeId);
        Instant now = Instant.now();
        int archivedNodes = subtreeNodeIds.isEmpty()
                ? 0
                : knowledgeNodeMapper.archiveNodesByIds(workspaceId, subtreeNodeIds, now);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_node.archived",
                "knowledge_node",
                nodeId,
                Map.of("name", existing.getName(), "archivedNodes", archivedNodes)
        );

        KnowledgeNodeEntity archived = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(archived != null ? archived : existing);
    }

    @Transactional
    public KnowledgeNodeResponse unarchiveNode(UUID workspaceId, UUID nodeId, NodeVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        knowledgeNodeMapper.acquireWorkspaceMoveLock(computeWorkspaceLockKey(workspaceId));

        KnowledgeNodeEntity existing = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }
        if (existing.getArchivedAt() == null) {
            return toNodeResponse(existing);
        }

        if (existing.getParentId() != null) {
            KnowledgeNodeEntity parent = knowledgeNodeMapper.findAnyByIdAndWorkspace(existing.getParentId(), workspaceId);
            if (parent == null || parent.getDeletedAt() != null || parent.getArchivedAt() != null) {
                throw new ConflictException(
                        "Parent knowledge node is archived or in trash; unarchive/restore the parent first or move this node to root"
                );
            }
        }

        List<UUID> subtreeNodeIds = knowledgeNodeMapper.findArchivedSubtreeNodeIds(workspaceId, nodeId);
        Instant now = Instant.now();
        int unarchivedNodes = subtreeNodeIds.isEmpty()
                ? 0
                : knowledgeNodeMapper.unarchiveNodesByIds(workspaceId, subtreeNodeIds, now);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_node.unarchived",
                "knowledge_node",
                nodeId,
                Map.of("name", existing.getName(), "unarchivedNodes", unarchivedNodes)
        );

        KnowledgeNodeEntity restored = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(restored != null ? restored : existing);
    }

    @Transactional
    public KnowledgeNodeResponse trashNode(UUID workspaceId, UUID nodeId, NodeVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        knowledgeNodeMapper.acquireWorkspaceMoveLock(computeWorkspaceLockKey(workspaceId));

        KnowledgeNodeEntity existing = knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        List<UUID> subtreeNodeIds = knowledgeNodeMapper.findActiveSubtreeNodeIds(workspaceId, nodeId);
        Instant now = Instant.now();
        int trashedNodes = knowledgeNodeMapper.trashNodesByIds(workspaceId, subtreeNodeIds, now);
        int trashedTasks = taskNodeCascadeApi.trashActiveTasksInNodes(workspaceId, subtreeNodeIds, now);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_node.trashed",
                "knowledge_node",
                nodeId,
                Map.of("name", existing.getName(), "trashedNodes", trashedNodes, "trashedTasks", trashedTasks)
        );

        KnowledgeNodeEntity trashed = knowledgeNodeMapper.findAnyByIdAndWorkspace(nodeId, workspaceId);
        return toNodeResponse(trashed);
    }

    @Transactional
    public KnowledgeNodeResponse restoreNode(UUID workspaceId, UUID nodeId, RestoreKnowledgeNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        knowledgeNodeMapper.acquireWorkspaceMoveLock(computeWorkspaceLockKey(workspaceId));

        KnowledgeNodeEntity trashed = knowledgeNodeMapper.findTrashedByIdAndWorkspace(nodeId, workspaceId);
        if (trashed == null) {
            throw new ResourceNotFoundException("Trashed knowledge node not found");
        }
        if (!Objects.equals(trashed.getVersion(), request.version())) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        List<UUID> trashedSubtreeIds = knowledgeNodeMapper.findTrashedSubtreeNodeIds(workspaceId, nodeId);

        UUID targetParentId;
        if (Boolean.TRUE.equals(request.moveToRoot())) {
            targetParentId = null;
        } else if (request.parentId() != null) {
            if (trashedSubtreeIds.contains(request.parentId())) {
                throw new ConflictException("Cannot restore a node under itself or its descendant");
            }
            KnowledgeNodeEntity targetParent = knowledgeNodeMapper.findActiveByIdAndWorkspace(request.parentId(), workspaceId);
            if (targetParent == null) {
                throw new ResourceNotFoundException("Target parent knowledge node not found in workspace");
            }
            targetParentId = request.parentId();
        } else if (trashed.getParentId() != null) {
            KnowledgeNodeEntity originalParent = knowledgeNodeMapper.findActiveByIdAndWorkspace(trashed.getParentId(), workspaceId);
            if (originalParent == null) {
                throw new ConflictException("Original parent knowledge node is in trash; restore parent first, specify a new parentId, or set moveToRoot=true");
            }
            targetParentId = trashed.getParentId();
        } else {
            targetParentId = null;
        }

        Instant now = Instant.now();
        int updatedRoot = knowledgeNodeMapper.restoreRootNodeAtomic(
                nodeId, workspaceId, targetParentId, request.version(), now);
        if (updatedRoot == 0) {
            throw new ConflictException("Knowledge node version conflict; please reload and retry");
        }

        List<UUID> descendantIds = trashedSubtreeIds.stream()
                .filter(id -> !id.equals(nodeId))
                .toList();
        int restoredDescendants = descendantIds.isEmpty()
                ? 0
                : knowledgeNodeMapper.restoreTrashedNodesByIds(workspaceId, descendantIds, now);
        int restoredTasks = taskNodeCascadeApi.restoreTrashedTasksInNodes(workspaceId, trashedSubtreeIds, now);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("name", trashed.getName());
        summary.put("parentId", targetParentId != null ? targetParentId.toString() : null);
        summary.put("restoredNodes", 1 + restoredDescendants);
        summary.put("restoredTasks", restoredTasks);
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "knowledge_node.restored", "knowledge_node", nodeId, summary);

        return toNodeResponse(knowledgeNodeMapper.findActiveByIdAndWorkspace(nodeId, workspaceId));
    }

    @Transactional
    public void permanentlyDeleteNode(UUID workspaceId, UUID nodeId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        knowledgeNodeMapper.acquireWorkspaceMoveLock(computeWorkspaceLockKey(workspaceId));

        KnowledgeNodeEntity target = knowledgeNodeMapper.findAnyByIdAndWorkspace(nodeId, workspaceId);
        if (target == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }
        if (target.getDeletedAt() == null) {
            throw new ConflictException("Knowledge node must be in Trash before permanent deletion");
        }

        List<UUID> subtreeIds = knowledgeNodeMapper.findAllSubtreeNodeIds(workspaceId, nodeId);
        int deletedTasks = taskNodeCascadeApi.permanentlyDeleteTasksInNodes(workspaceId, subtreeIds);
        knowledgeNodeMapper.clearParentForNodes(workspaceId, subtreeIds);
        int deletedNodes = knowledgeNodeMapper.deleteNodesByIdsPermanent(workspaceId, subtreeIds);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "knowledge_node.permanently_deleted",
                "knowledge_node",
                nodeId,
                Map.of("name", target.getName(), "deletedNodes", deletedNodes, "deletedTasks", deletedTasks)
        );
    }

    @Override
    public void requireActiveNodeInWorkspace(UUID nodeId, UUID workspaceId) {
        if (!isActiveNodeInWorkspace(nodeId, workspaceId)) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }
    }

    @Override
    public boolean isActiveNodeInWorkspace(UUID nodeId, UUID workspaceId) {
        return knowledgeNodeMapper.findUnarchivedByIdAndWorkspace(nodeId, workspaceId) != null;
    }

    @Override
    public Map<UUID, String> findActiveNodeNamesByIds(UUID workspaceId, Collection<UUID> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return Map.of();
        }
        Set<UUID> targetIds = new HashSet<>(nodeIds);
        Map<UUID, String> result = new LinkedHashMap<>();
        for (KnowledgeNodeEntity node : knowledgeNodeMapper.findActiveByWorkspaceOrdered(workspaceId)) {
            if (targetIds.contains(node.getId())) {
                result.put(node.getId(), node.getName());
            }
        }
        return result;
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
                Boolean.TRUE.equals(node.getIsFavorite()),
                node.getPinnedX(),
                node.getPinnedY(),
                node.getArchivedAt(),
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
                Boolean.TRUE.equals(entity.getIsFavorite()),
                entity.getPinnedX(),
                entity.getPinnedY(),
                entity.getArchivedAt(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
