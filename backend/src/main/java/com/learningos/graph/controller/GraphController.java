package com.learningos.graph.controller;

import com.learningos.graph.service.GraphService;
import com.learningos.graph.vo.LocalGraphResponse;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Knowledge Graph", description = "Subtree-aggregated knowledge graph, local graph, and authoritative task statistics")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class GraphController {

    private final GraphService graphService;

    public GraphController(GraphService graphService) {
        this.graphService = graphService;
    }

    @Operation(summary = "Fetch knowledge nodes with subtree-aggregated task statistics and default color keys (excludes archived nodes by default)")
    @GetMapping("/graph")
    public WorkspaceGraphResponse getWorkspaceGraph(
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return graphService.getWorkspaceGraph(workspaceId, includeArchived);
    }

    @Operation(summary = "Fetch a 1-hop or 2-hop local knowledge graph centered on a specific knowledge node")
    @GetMapping("/nodes/{nodeId}/local-graph")
    public LocalGraphResponse getLocalGraph(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @RequestParam(defaultValue = "1") int depth
    ) {
        return graphService.getLocalGraph(workspaceId, nodeId, depth);
    }
}
