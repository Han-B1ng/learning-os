package com.learningos.integration.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

@Schema(description = "Search query for listing accessible Notion pages")
public record NotionSearchRequest(
        @Schema(description = "Optional search keyword")
        @Size(max = 200, message = "query must not exceed 200 characters")
        String query,

        @Schema(description = "Maximum pages to return (1..50, default 20)")
        @Min(value = 1, message = "pageSize must be at least 1")
        @Max(value = 50, message = "pageSize must not exceed 50")
        Integer pageSize
) {
}
