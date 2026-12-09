package com.learningos.integration.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Summary of a Notion page returned by on-demand search")
public record NotionPageSummaryResponse(
        String pageId,
        String title,
        String url,
        String lastEditedTime
) {
}
