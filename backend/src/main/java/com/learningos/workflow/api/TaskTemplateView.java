package com.learningos.workflow.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TaskTemplateView(
        UUID id,
        UUID workspaceId,
        String name,
        String descriptionTemplate,
        String defaultPriority,
        List<String> subtaskTitles,
        int sort,
        Instant createdAt,
        Instant updatedAt
) {
}
