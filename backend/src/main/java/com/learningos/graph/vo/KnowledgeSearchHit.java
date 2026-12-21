package com.learningos.graph.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Workspace knowledge search result")
public record KnowledgeSearchHit(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"node", "task", "review", "resource"}) String type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        UUID nodeId,
        UUID taskId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        String identifier,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String nodePath,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String snippet,
        @Schema(description = "External URL for resource hits") String url
) {
}
