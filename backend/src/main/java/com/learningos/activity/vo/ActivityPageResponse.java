package com.learningos.activity.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Cursor-paginated workspace activity log page")
public record ActivityPageResponse(
        List<ActivityLogResponse> items,
        @Schema(description = "Opaque cursor to fetch the next page; null when no more items", nullable = true)
        String nextCursor,
        boolean hasMore
) {
}
