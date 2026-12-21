package com.learningos.task.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Bulk read of an authorized workspace's tasks, dependencies, and resources. */
public interface TaskExportQueryApi {
    Snapshot loadTasks(UUID workspaceId);

    record Snapshot(List<Task> tasks, List<Dependency> dependencies, List<Resource> resources) {}

    record Task(UUID id, UUID nodeId, UUID parentId, long number, String title, String description,
                String status, boolean done, String priority, LocalDate startDate, LocalDate dueDate,
                Instant updatedAt) {}

    record Dependency(UUID blockerId, UUID blockedId) {}

    record Resource(UUID targetId, String title, String url) {}
}
