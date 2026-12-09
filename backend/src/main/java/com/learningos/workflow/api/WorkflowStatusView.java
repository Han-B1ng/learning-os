package com.learningos.workflow.api;

import java.util.UUID;

public record WorkflowStatusView(
        UUID id,
        UUID workspaceId,
        UUID scopeNodeId,
        String name,
        String color,
        String category,
        int sort,
        boolean isDefault
) {
}
