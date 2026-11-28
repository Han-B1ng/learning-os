package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Detailed task representation including active subtasks")
public record TaskDetailResponse(
        UUID id,
        UUID workspaceId,
        UUID nodeId,
        UUID parentTaskId,
        String title,
        String description,
        UUID statusId,
        Integer sort,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        List<TaskResponse> subtasks
) {
}
