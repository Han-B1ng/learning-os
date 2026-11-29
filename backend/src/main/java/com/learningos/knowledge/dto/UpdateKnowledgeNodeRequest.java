package com.learningos.knowledge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Request payload for updating node metadata, favorite flag, pinned graph coordinates, or sibling sort order")
public record UpdateKnowledgeNodeRequest(
        @Schema(description = "Updated node name (optional; if provided, must not be blank)", example = "OS Kernel")
        @Size(max = 200, message = "name must not exceed 200 characters")
        String name,

        @Schema(description = "Updated node description (optional)")
        String description,

        @Schema(description = "Updated node icon (optional)", example = "terminal")
        @Size(max = 64, message = "icon must not exceed 64 characters")
        String icon,

        @Schema(description = "Updated sibling sort order (optional)", example = "10")
        Integer sort,

        @Schema(description = "Star/favorite flag for sidebar pinning (optional)")
        Boolean isFavorite,

        @Schema(description = "Pinned graph X coordinate (optional)")
        Double pinnedX,

        @Schema(description = "Pinned graph Y coordinate (optional)")
        Double pinnedY,

        @Schema(description = "Set true to clear pinnedX and pinnedY back to auto-layout")
        Boolean clearPin,

        @Schema(description = "Expected optimistic lock version", example = "0")
        @NotNull(message = "version is required")
        Long version
) {
    public UpdateKnowledgeNodeRequest(String name, String description, String icon, Integer sort, Long version) {
        this(name, description, icon, sort, null, null, null, null, version);
    }
}
