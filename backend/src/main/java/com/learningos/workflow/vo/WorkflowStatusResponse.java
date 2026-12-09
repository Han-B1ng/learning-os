package com.learningos.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Workflow status representation for a workspace or scoped knowledge node")
public record WorkflowStatusResponse(
        UUID id,
        UUID scopeNodeId,
        String name,
        String color,
        String category,
        int sort,
        boolean isDefault
) {
}
