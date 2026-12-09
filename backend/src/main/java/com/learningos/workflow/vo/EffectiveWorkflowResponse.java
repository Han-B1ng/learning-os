package com.learningos.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Effective workflow resolved for a knowledge node via nearest-ancestor inheritance")
public record EffectiveWorkflowResponse(
        UUID nodeId,
        boolean hasDirectOverride,
        UUID effectiveScopeNodeId,
        String effectiveScopeNodeName,
        List<WorkflowStatusResponse> statuses
) {
}
