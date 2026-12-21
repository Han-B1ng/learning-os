package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Detailed task representation including subtasks, secondary linked nodes, and prerequisite dependencies")
public record TaskDetailResponse(
        UUID id,
        UUID workspaceId,
        long taskNumber,
        String identifier,
        UUID nodeId,
        String nodeName,
        UUID parentTaskId,
        String title,
        String description,
        UUID statusId,
        String priority,
        LocalDate startDate,
        LocalDate dueDate,
        Instant snoozedUntil,
        boolean isBlocked,
        Integer sort,
        Instant archivedAt,
        Instant deletedAt,
        Long version,
        Instant createdAt,
        UUID assigneeUserId,
        String assigneeDisplayName,
        Instant updatedAt,
        List<TaskResponse> subtasks,
        List<TaskLinkedNodeResponse> linkedNodes,
        List<TaskBriefResponse> blockedBy,
        List<TaskBriefResponse> blocking
) {
}
