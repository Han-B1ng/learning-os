package com.learningos.task.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Public interface of the task module for counting and migrating task workflow statuses
 * when a knowledge node's scoped workflow is created or removed.
 */
public interface TaskWorkflowMigrationApi {

    /**
     * Counts all tasks (including archived and soft-deleted) in {@code nodeIds}
     * grouped by their current {@code status_id}.
     */
    Map<UUID, Long> countTasksByStatusIdInNodes(UUID workspaceId, List<UUID> nodeIds);

    /**
     * Bulk-migrates all tasks (including archived and soft-deleted) in {@code nodeIds}
     * according to {@code statusIdMapping} (oldStatusId -> newStatusId).
     */
    int migrateTaskStatusesInNodes(UUID workspaceId, List<UUID> nodeIds, Map<UUID, UUID> statusIdMapping);
}
