package com.learningos.integration.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "On-demand Markdown outline preview fetched from a linked Notion resource")
public record NotionPagePreviewResponse(
        UUID resourceId,
        String pageId,
        String title,
        String url,
        String markdownSummary,
        boolean truncated,
        Instant syncedAt
) {
}
