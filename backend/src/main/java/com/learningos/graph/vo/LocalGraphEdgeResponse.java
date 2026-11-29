package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Parent-child hierarchy edge in a local knowledge graph")
public record LocalGraphEdgeResponse(
        UUID parentNodeId,
        UUID childNodeId
) {
}
