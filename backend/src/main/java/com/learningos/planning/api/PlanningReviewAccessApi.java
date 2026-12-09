package com.learningos.planning.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Public read-only interface of the planning module for external archive adapters.
 */
public interface PlanningReviewAccessApi {

    record TaskReviewSnapshot(
            Instant reviewedAt,
            String outcome,
            String note,
            LocalDate nextReviewDate
    ) {
    }

    List<TaskReviewSnapshot> listReviewsForTask(UUID workspaceId, UUID taskId, int limit);
}
