package com.learningos.graph.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.graph.mapper.GraphLinkRow;
import com.learningos.graph.mapper.GraphNodeStatsRow;
import com.learningos.graph.mapper.GraphQueryMapper;
import com.learningos.graph.vo.GraphLinkResponse;
import com.learningos.graph.vo.GraphNodeResponse;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;

import java.util.List;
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
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<GraphNodeResponse> nodes = graphQueryMapper.queryWorkspaceGraphStats(workspaceId).stream()
                .map(this::toGraphNode)
                .toList();
        List<GraphLinkResponse> links = graphQueryMapper.queryWorkspaceGraphLinks(workspaceId).stream()
                .map(this::toGraphLink)
                .toList();
        return new WorkspaceGraphResponse(workspaceId, nodes, links);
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
    static String computeDefaultColorKey(long effective, long done, long inProgress, long review) {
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
