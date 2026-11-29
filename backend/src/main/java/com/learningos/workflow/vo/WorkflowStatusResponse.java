package com.learningos.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Workflow status representation for a workspace")
public record WorkflowStatusResponse(
        UUID id,
        String name,
        String color,
        String category,
        int sort,
        boolean isDefault
) {
}
