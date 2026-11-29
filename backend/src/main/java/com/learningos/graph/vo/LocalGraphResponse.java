package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Local knowledge graph neighborhood (1-hop or 2-hop) centered on a knowledge node")
public record LocalGraphResponse(
        UUID workspaceId,
        UUID centerNodeId,
        int depth,
        List<GraphNodeResponse> nodes,
        List<LocalGraphEdgeResponse> hierarchyEdges,
        List<GraphLinkResponse> links
) {
}
