package com.learningos.graph.controller;

import com.learningos.graph.service.GraphService;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Knowledge Graph", description = "Subtree-aggregated knowledge graph and authoritative task statistics")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/graph")
public class GraphController {

    private final GraphService graphService;

    public GraphController(GraphService graphService) {
        this.graphService = graphService;
    }

    @Operation(summary = "Fetch all active knowledge nodes with subtree-aggregated task statistics and default color keys")
    @GetMapping
    public WorkspaceGraphResponse getWorkspaceGraph(@PathVariable UUID workspaceId) {
        return graphService.getWorkspaceGraph(workspaceId);
    }
}
