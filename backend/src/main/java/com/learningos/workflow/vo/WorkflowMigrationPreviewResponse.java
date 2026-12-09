package com.learningos.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Preview of task status migration when removing a node workflow override or moving tasks to another scope")
public record WorkflowMigrationPreviewResponse(
        UUID sourceScopeNodeId,
        UUID targetScopeNodeId,
        String targetScopeNodeName,
        long affectedTaskCount,
        List<WorkflowMigrationMappingItem> mappings
) {
}
