package com.learningos.workflow.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;

import java.util.List;

@Schema(description = "Optional custom 6-category statuses when enabling a node-scoped workflow override")
public record CreateNodeWorkflowOverrideRequest(
        @Schema(description = "Optional list of custom statuses covering all 6 required categories")
        List<@Valid WorkflowStatusSeedItem> statuses
) {
}
