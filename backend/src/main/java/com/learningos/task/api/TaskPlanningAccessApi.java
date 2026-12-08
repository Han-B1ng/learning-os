package com.learningos.task.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Public read-only interface of the task module for planning (cycles, milestones, and reviews).
 */
public interface TaskPlanningAccessApi {

    /**
     * Verifies that {@code taskId} exists in {@code workspaceId} and is not soft-deleted;
     * throws {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    TaskPlanningSummary requireActiveTaskInWorkspace(UUID taskId, UUID workspaceId);

    /**
     * Batch-loads active (non-deleted) task summaries in {@code workspaceId} keyed by task ID.
     */
    Map<UUID, TaskPlanningSummary> findActiveTasksByIds(UUID workspaceId, Collection<UUID> taskIds);
}
