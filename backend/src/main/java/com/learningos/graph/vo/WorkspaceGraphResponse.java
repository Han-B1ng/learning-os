package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Workspace knowledge graph payload with subtree-aggregated node statistics")
public record WorkspaceGraphResponse(
        UUID workspaceId,
        List<GraphNodeResponse> nodes
) {
}
