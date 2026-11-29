package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Intra-workspace reference link rendered as a dashed edge in the knowledge graph")
public record GraphLinkResponse(
        UUID id,
        UUID sourceNodeId,
        UUID targetNodeId,
        Instant createdAt
) {
}
