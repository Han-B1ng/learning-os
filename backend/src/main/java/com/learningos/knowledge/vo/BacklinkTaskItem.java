package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "A task referencing or mentioning the target knowledge node")
public record BacklinkTaskItem(
        UUID id,
        String identifier,
        String title,
        @Schema(nullable = true)
        UUID nodeId,
        UUID statusId,
        String priority,
        @Schema(description = "Reference source type", allowableValues = {"task_knowledge_link", "mention"})
        String sourceType
) {
}
