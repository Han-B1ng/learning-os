package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Intra-workspace reference link between two knowledge nodes")
public record KnowledgeLinkResponse(
        UUID id,
        UUID workspaceId,
        UUID sourceNodeId,
        UUID targetNodeId,
        Instant createdAt
) {
}
