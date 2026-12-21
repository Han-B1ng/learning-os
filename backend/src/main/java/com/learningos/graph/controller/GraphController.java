package com.learningos.graph.controller;

import com.learningos.graph.service.GraphService;
import com.learningos.graph.service.KnowledgeSearchService;
import com.learningos.graph.vo.KnowledgeSearchHit;
import com.learningos.graph.vo.LocalGraphResponse;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Knowledge Graph", description = "Subtree-aggregated knowledge graph, local graph, and authoritative task statistics")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class GraphController {

    private final GraphService graphService;

    private final KnowledgeSearchService knowledgeSearch;

    public GraphController(GraphService graphService, KnowledgeSearchService knowledgeSearch) {
        this.graphService = graphService;
        this.knowledgeSearch = knowledgeSearch;
    }

    @Operation(summary = "Search workspace knowledge, task notes, reviews, and resources")
    @GetMapping(value = "/graph/search", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<KnowledgeSearchHit> search(
            @PathVariable UUID workspaceId,
            @RequestParam @NotBlank String q,
            @RequestParam(defaultValue = "node,task,review,resource") List<String> types,
            @RequestParam(required = false) UUID nodeId,
            @RequestParam(defaultValue = "false") boolean includeSubtree,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit
    ) {
        if (!List.of("node", "task", "review", "resource").containsAll(types)) {
            throw new IllegalArgumentException("types must contain node, task, review or resource");
        }
        return knowledgeSearch.search(workspaceId, q.strip(), types, nodeId, includeSubtree, limit);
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
