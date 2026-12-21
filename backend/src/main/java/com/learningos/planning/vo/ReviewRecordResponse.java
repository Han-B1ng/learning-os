package com.learningos.planning.vo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record ReviewRecordResponse(
        UUID id,
        UUID workspaceId,
        UUID nodeId,
        String nodeName,
        UUID taskId,
        String taskTitle,
        String taskIssueKey,
        String outcome,
        String note,
        LocalDate nextReviewDate,
        Instant reviewedAt,
        Instant createdAt,
        UUID reviewerUserId,
        String reviewerDisplayName,
        Instant updatedAt
) {
}
