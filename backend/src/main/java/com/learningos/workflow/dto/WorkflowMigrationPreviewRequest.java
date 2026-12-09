package com.learningos.workflow.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Optional target node ID to preview workflow status migration; omit to preview removing the node override")
public record WorkflowMigrationPreviewRequest(
        @Schema(description = "Optional target node ID")
        UUID targetNodeId
) {
}
