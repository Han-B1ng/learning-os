package com.learningos.knowledge.service;

import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import com.learningos.knowledge.mapper.KnowledgeNodeMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Dedicated leaf implementation of {@link KnowledgeNodeAccessApi} depending only on {@link KnowledgeNodeMapper}
 * so workflow/task/planning modules can query knowledge nodes without circular bean dependencies.
 */
@Service
public class KnowledgeNodeAccessServiceImpl implements KnowledgeNodeAccessApi {

    private final KnowledgeNodeMapper knowledgeNodeMapper;

    public KnowledgeNodeAccessServiceImpl(KnowledgeNodeMapper knowledgeNodeMapper) {
        this.knowledgeNodeMapper = knowledgeNodeMapper;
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

    @Override
    public List<NodeAncestor> findAncestorChain(UUID workspaceId, UUID nodeId) {
        List<KnowledgeNodeEntity> allNodes = knowledgeNodeMapper.findAllByWorkspaceOrdered(workspaceId);
        Map<UUID, KnowledgeNodeEntity> byId = new LinkedHashMap<>();
        for (KnowledgeNodeEntity n : allNodes) {
            byId.put(n.getId(), n);
        }
        KnowledgeNodeEntity current = byId.get(nodeId);
        if (current == null) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }
        List<NodeAncestor> chain = new ArrayList<>();
        Set<UUID> visited = new HashSet<>();
        while (current != null && visited.add(current.getId())) {
            chain.add(new NodeAncestor(current.getId(), current.getName()));
            UUID parentId = current.getParentId();
            current = parentId != null ? byId.get(parentId) : null;
        }
        return chain;
    }

    @Override
    public List<UUID> findDirectlyGovernedSubtreeNodeIds(
            UUID workspaceId,
            UUID rootNodeId,
            Set<UUID> overridingScopeNodeIds
    ) {
        List<KnowledgeNodeEntity> allNodes = knowledgeNodeMapper.findAllByWorkspaceOrdered(workspaceId);
        Map<UUID, List<UUID>> childrenByParent = new LinkedHashMap<>();
        boolean foundRoot = false;
        for (KnowledgeNodeEntity n : allNodes) {
            if (n.getId().equals(rootNodeId)) {
                foundRoot = true;
            }
            if (n.getParentId() != null) {
                childrenByParent.computeIfAbsent(n.getParentId(), k -> new ArrayList<>()).add(n.getId());
            }
        }
        if (!foundRoot) {
            throw new ResourceNotFoundException("Knowledge node not found in workspace");
        }
        Set<UUID> overrides = overridingScopeNodeIds != null ? overridingScopeNodeIds : Set.of();
        List<UUID> governed = new ArrayList<>();
        ArrayDeque<UUID> queue = new ArrayDeque<>();
        Set<UUID> visited = new HashSet<>();
        queue.add(rootNodeId);
        visited.add(rootNodeId);
        while (!queue.isEmpty()) {
            UUID currentId = queue.poll();
            governed.add(currentId);
            for (UUID childId : childrenByParent.getOrDefault(currentId, List.of())) {
                if (overrides.contains(childId)) {
                    continue;
                }
                if (visited.add(childId)) {
                    queue.add(childId);
                }
            }
        }
        return governed;
    }
}
