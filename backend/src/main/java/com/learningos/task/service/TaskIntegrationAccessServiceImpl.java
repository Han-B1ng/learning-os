package com.learningos.task.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.task.api.TaskIntegrationAccessApi;
import com.learningos.task.entity.ExternalResourceEntity;
import com.learningos.task.mapper.ExternalResourceMapper;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.mapper.TaskViewRow;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TaskIntegrationAccessServiceImpl implements TaskIntegrationAccessApi {

    private final TaskMapper taskMapper;
    private final ExternalResourceMapper externalResourceMapper;
    private final ApplicationEventPublisher eventPublisher;

    public TaskIntegrationAccessServiceImpl(
            TaskMapper taskMapper,
            ExternalResourceMapper externalResourceMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.taskMapper = taskMapper;
        this.externalResourceMapper = externalResourceMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public TaskArchiveSnapshot requireTaskForArchive(UUID workspaceId, UUID taskId) {
        TaskViewRow row = taskMapper.findTaskViewById(taskId, workspaceId);
        if (row == null || row.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Task not found");
        }
        return new TaskArchiveSnapshot(
                row.getId(),
                row.getTaskNumber(),
                row.identifier(),
                row.getTitle(),
                row.getDescription(),
                row.getStatusId(),
                row.getNodeId(),
                row.getNodeName(),
                row.getPriority(),
                row.getDueDate()
        );
    }

    @Override
    public ExternalResourceSnapshot requireExternalResource(UUID workspaceId, UUID resourceId) {
        ExternalResourceEntity entity = externalResourceMapper.findByIdAndWorkspace(resourceId, workspaceId);
        if (entity == null) {
            throw new ResourceNotFoundException("External resource not found");
        }
        return new ExternalResourceSnapshot(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getNodeId(),
                entity.getTaskId(),
                entity.getTitle(),
                entity.getUrl(),
                entity.getResourceType()
        );
    }

    @Override
    @Transactional
    public UUID attachNoteResourceToTask(UUID workspaceId, UUID taskId, String title, String url) {
        String safeUrl = ExternalResourceService.validateSafeHttpUrl(url);
        if (taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId) == null) {
            throw new ResourceNotFoundException("Task not found in workspace");
        }
        String trimmedTitle = title == null || title.isBlank() ? "Notion Archive" : title.trim();
        if (trimmedTitle.length() > 200) {
            trimmedTitle = trimmedTitle.substring(0, 200);
        }
        ExternalResourceEntity entity = new ExternalResourceEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setNodeId(null);
        entity.setTaskId(taskId);
        entity.setTitle(trimmedTitle);
        entity.setUrl(safeUrl);
        entity.setResourceType("note");
        entity.setSort(0);
        externalResourceMapper.insert(entity);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "external_resource", entity.getId(), "external_resource.created"));
        return entity.getId();
    }
}
