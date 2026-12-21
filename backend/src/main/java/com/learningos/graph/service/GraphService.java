package com.learningos.graph.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.graph.mapper.GraphLinkRow;
import com.learningos.graph.mapper.GraphNodeStatsRow;
import com.learningos.graph.mapper.GraphQueryMapper;
import com.learningos.graph.vo.GraphLinkResponse;
import com.learningos.graph.vo.GraphNodeResponse;
import com.learningos.graph.vo.LocalGraphEdgeResponse;
import com.learningos.graph.vo.LocalGraphResponse;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

@Service
public class GraphService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final GraphQueryMapper graphQueryMapper;

    public GraphService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            GraphQueryMapper graphQueryMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.graphQueryMapper = graphQueryMapper;
    }

    public WorkspaceGraphResponse getWorkspaceGraph(UUID workspaceId) {
        return getWorkspaceGraph(workspaceId, false);
    }

    public WorkspaceGraphResponse getWorkspaceGraph(UUID workspaceId, boolean includeArchived) {
        List<GraphNodeResponse> nodes = getWorkspaceStats(workspaceId, includeArchived);
        List<GraphLinkResponse> links = graphQueryMapper.queryWorkspaceGraphLinks(workspaceId, includeArchived).stream()
                .map(this::toGraphLink)
                .toList();
        return new WorkspaceGraphResponse(workspaceId, nodes, links);
    }

    public List<GraphNodeResponse> getWorkspaceStats(UUID workspaceId, boolean includeArchived) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return graphQueryMapper.queryWorkspaceGraphStats(workspaceId, includeArchived).stream()
                .map(this::toGraphNode)
                .toList();
    }

    public LocalGraphResponse getLocalGraph(UUID workspaceId, UUID centerNodeId, int depth) {
        if (depth != 1 && depth != 2) {
            throw new IllegalArgumentException("depth must be 1 or 2");
        }
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<GraphNodeResponse> allNodes = graphQueryMapper.queryWorkspaceGraphStats(workspaceId, true).stream()
                .map(this::toGraphNode)
                .toList();
        Map<UUID, GraphNodeResponse> nodeById = new HashMap<>();
        for (GraphNodeResponse node : allNodes) {
            nodeById.put(node.id(), node);
        }
        GraphNodeResponse centerNode = nodeById.get(centerNodeId);
        if (centerNode == null) {
            throw new ResourceNotFoundException("Knowledge node not found");
        }
        boolean includeArchived = centerNode.archivedAt() != null;
        if (!includeArchived) {
            allNodes = allNodes.stream().filter(n -> n.archivedAt() == null).toList();
            nodeById.clear();
            for (GraphNodeResponse node : allNodes) {
                nodeById.put(node.id(), node);
            }
        }

        List<GraphLinkResponse> allLinks = graphQueryMapper.queryWorkspaceGraphLinks(workspaceId, includeArchived).stream()
                .map(this::toGraphLink)
                .toList();

        // Build undirected adjacency across parent-child hierarchy and knowledge_links
        Map<UUID, Set<UUID>> adjacency = new HashMap<>();
        for (GraphNodeResponse node : allNodes) {
            adjacency.computeIfAbsent(node.id(), k -> new HashSet<>());
            if (node.parentId() != null && nodeById.containsKey(node.parentId())) {
                adjacency.computeIfAbsent(node.id(), k -> new HashSet<>()).add(node.parentId());
                adjacency.computeIfAbsent(node.parentId(), k -> new HashSet<>()).add(node.id());
            }
        }
        for (GraphLinkResponse link : allLinks) {
            if (nodeById.containsKey(link.sourceNodeId()) && nodeById.containsKey(link.targetNodeId())) {
                adjacency.computeIfAbsent(link.sourceNodeId(), k -> new HashSet<>()).add(link.targetNodeId());
                adjacency.computeIfAbsent(link.targetNodeId(), k -> new HashSet<>()).add(link.sourceNodeId());
            }
        }

        // BFS up to `depth` hops
        Map<UUID, Integer> distances = new HashMap<>();
        Queue<UUID> queue = new ArrayDeque<>();
        distances.put(centerNodeId, 0);
        queue.add(centerNodeId);
        while (!queue.isEmpty()) {
            UUID current = queue.poll();
            int currentDepth = distances.get(current);
            if (currentDepth >= depth) {
                continue;
            }
            for (UUID neighbor : adjacency.getOrDefault(current, Set.of())) {
                if (!distances.containsKey(neighbor)) {
                    distances.put(neighbor, currentDepth + 1);
                    queue.add(neighbor);
                }
            }
        }

        Set<UUID> includedIds = distances.keySet();
        List<GraphNodeResponse> localNodes = allNodes.stream()
                .filter(n -> includedIds.contains(n.id()))
                .toList();
        List<LocalGraphEdgeResponse> hierarchyEdges = new ArrayList<>();
        for (GraphNodeResponse node : localNodes) {
            if (node.parentId() != null && includedIds.contains(node.parentId())) {
                hierarchyEdges.add(new LocalGraphEdgeResponse(node.parentId(), node.id()));
            }
        }
        List<GraphLinkResponse> localLinks = allLinks.stream()
                .filter(l -> includedIds.contains(l.sourceNodeId()) && includedIds.contains(l.targetNodeId()))
                .toList();

        return new LocalGraphResponse(workspaceId, centerNodeId, depth, localNodes, hierarchyEdges, localLinks);
    }

    private GraphLinkResponse toGraphLink(GraphLinkRow row) {
        return new GraphLinkResponse(row.getId(), row.getSourceNodeId(), row.getTargetNodeId(), row.getCreatedAt());
    }

    private GraphNodeResponse toGraphNode(GraphNodeStatsRow row) {
        long effective = row.getEffectiveTaskCount();
        long done = row.getDoneCount();
        long inProgress = row.getInProgressCount();
        long review = row.getReviewCount();
        long backlog = row.getBacklogCount();
        long todo = row.getTodoCount();

        Double completionRate = effective == 0 ? null : (double) done / effective;
        String defaultColorKey = computeDefaultColorKey(effective, done, inProgress, review);

        return new GraphNodeResponse(
                row.getId(),
                row.getParentId(),
                row.getName(),
                row.getIcon(),
                row.getSort(),
                row.isFavorite(),
                row.getPinnedX(),
                row.getPinnedY(),
                row.getArchivedAt(),
                effective,
                done,
                inProgress,
                review,
                backlog,
                todo,
                completionRate,
                defaultColorKey
        );
    }

    /**
     * Computes default node color key strictly following DEC-012 / DEC-030 priority:
     * 1) inProgressCount > 0 -> "blue"
     * 2) reviewCount > 0 -> "yellow"
     * 3) effectiveTaskCount > 0 && doneCount == effectiveTaskCount -> "green"
     * 4) doneCount > 0 && doneCount < effectiveTaskCount -> "purple"
     * 5) otherwise (empty or all backlog/todo) -> "gray"
     */
    public static String computeDefaultColorKey(long effective, long done, long inProgress, long review) {
        if (inProgress > 0) {
            return "blue";
        }
        if (review > 0) {
            return "yellow";
        }
        if (effective > 0 && done == effective) {
            return "green";
        }
        if (done > 0 && done < effective) {
            return "purple";
        }
        return "gray";
    }
}
