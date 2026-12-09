package com.learningos.workflow.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Per-category status mapping row for workflow migration preview")
public record WorkflowMigrationMappingItem(
        String category,
        UUID fromStatusId,
        String fromStatusName,
        UUID toStatusId,
        String toStatusName,
        long taskCount
) {
}
