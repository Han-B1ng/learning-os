package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "A knowledge node referencing or mentioning the target node")
public record BacklinkNodeItem(
        UUID id,
        String name,
        String icon,
        @Schema(description = "Reference source type", allowableValues = {"knowledge_link", "mention"})
        String sourceType,
        @Schema(description = "Link ID when sourceType is knowledge_link, otherwise null", nullable = true)
        UUID linkId
) {
}
