package com.learningos.task.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Public interface of the task module for external integration adapters (e.g., Notion preview & archive).
 */
public interface TaskIntegrationAccessApi {

    record TaskArchiveSnapshot(
            UUID id,
            long taskNumber,
            String identifier,
            String title,
            String description,
            UUID statusId,
            UUID nodeId,
            String nodeName,
            String priority,
            LocalDate dueDate
    ) {
    }

    record ExternalResourceSnapshot(
            UUID id,
            UUID workspaceId,
            UUID nodeId,
            UUID taskId,
            String title,
            String url,
            String resourceType
    ) {
    }

    TaskArchiveSnapshot requireTaskForArchive(UUID workspaceId, UUID taskId);

    ExternalResourceSnapshot requireExternalResource(UUID workspaceId, UUID resourceId);

    UUID attachNoteResourceToTask(UUID workspaceId, UUID taskId, String title, String url);
}
