package com.learningos.task.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public interface of the task module for cascading trash/restore when a knowledge node subtree
 * is moved to trash or restored. Kept separate from {@code TaskService} to avoid circular dependencies.
 */
public interface TaskNodeCascadeApi {

    int trashActiveTasksInNodes(UUID workspaceId, List<UUID> nodeIds, Instant deletedAt);

    int restoreTrashedTasksInNodes(UUID workspaceId, List<UUID> nodeIds, Instant restoredAt);

    int permanentlyDeleteTasksInNodes(UUID workspaceId, List<UUID> nodeIds);
}
