package com.learningos.integration.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Optional target Notion parent page ID or URL when archiving a task")
public record ArchiveTaskToNotionRequest(
        @Schema(description = "Optional parent Notion page ID or URL; falls back to defaultParentPageId")
        @Size(max = 512, message = "parentPageId must not exceed 512 characters")
        String parentPageId
) {
}
