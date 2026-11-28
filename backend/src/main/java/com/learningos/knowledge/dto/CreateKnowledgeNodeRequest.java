package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for creating a knowledge node")
public record CreateKnowledgeNodeRequest(
        @Schema(description = "Optional parent node ID within the same workspace; null creates a top-level node")
        UUID parentId,

        @Schema(description = "Node display name", example = "Operating Systems")
        @NotBlank(message = "name must not be blank")
        @Size(max = 200, message = "name must not exceed 200 characters")
        String name,

        @Schema(description = "Optional node description")
        String description,

        @Schema(description = "Optional node icon identifier", example = "layers")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Sibling sort order (defaults to 0)", example = "0")
        Integer sort
) {
}
