package com.learningos.integration.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Result of one-way archiving a Learning OS task summary to Notion")
public record NotionArchiveResultResponse(
        UUID taskId,
        String pageId,
        String pageUrl,
        String title,
        UUID createdResourceId
) {
}
