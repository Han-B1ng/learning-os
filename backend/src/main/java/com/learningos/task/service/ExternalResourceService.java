package com.learningos.task.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.task.dto.CreateExternalResourceRequest;
import com.learningos.task.entity.ExternalResourceEntity;
import com.learningos.task.mapper.ExternalResourceMapper;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.vo.ExternalResourceResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ExternalResourceService {

    private static final Set<String> ALLOWED_TYPES = Set.of("link", "note");

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final TaskMapper taskMapper;
    private final ExternalResourceMapper externalResourceMapper;
    private final ApplicationEventPublisher eventPublisher;

    public ExternalResourceService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            TaskMapper taskMapper,
            ExternalResourceMapper externalResourceMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.taskMapper = taskMapper;
        this.externalResourceMapper = externalResourceMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ExternalResourceResponse createResource(UUID workspaceId, CreateExternalResourceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        if (request.nodeId() == null && request.taskId() == null) {
            throw new IllegalArgumentException("At least one of nodeId or taskId is required");
        }
        String validatedUrl = validateSafeHttpUrl(request.url());
        String resourceType = request.resourceType() == null || request.resourceType().isBlank()
                ? "link"
                : request.resourceType().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(resourceType)) {
            throw new IllegalArgumentException("resourceType must be 'link' or 'note'");
        }

        if (request.nodeId() != null) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(request.nodeId(), workspaceId);
        }
        if (request.taskId() != null && taskMapper.findActiveByIdAndWorkspace(request.taskId(), workspaceId) == null) {
            throw new ResourceNotFoundException("Task not found in workspace");
        }

        ExternalResourceEntity entity = new ExternalResourceEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setNodeId(request.nodeId());
        entity.setTaskId(request.taskId());
        entity.setTitle(request.title().trim());
        entity.setUrl(validatedUrl);
        entity.setResourceType(resourceType);
        entity.setSort(request.sort() != null ? request.sort() : 0);
        externalResourceMapper.insert(entity);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "external_resource", entity.getId(), "external_resource.created"));

        return toResponse(entity);
    }

    public List<ExternalResourceResponse> listResources(UUID workspaceId, UUID nodeId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        return externalResourceMapper.findByWorkspace(workspaceId, nodeId, taskId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteResource(UUID workspaceId, UUID resourceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        int deleted = externalResourceMapper.deleteByIdAndWorkspace(resourceId, workspaceId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("External resource not found");
        }
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "external_resource", resourceId, "external_resource.deleted"));
    }

    /**
     * Strictly permits only {@code http://} and {@code https://} URLs to prevent XSS via
     * {@code javascript:}, {@code data:}, or other dangerous URI schemes.
     */
    static String validateSafeHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("URL must not be blank");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.codePointCount(0, trimmed.length()) > 2048) {
            throw new IllegalArgumentException("URL must not exceed 2048 characters");
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new IllegalArgumentException("URL must start with http:// or https://");
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new IllegalArgumentException("Invalid http(s) URL");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid http(s) URL");
        }
        return trimmed;
    }

    private ExternalResourceResponse toResponse(ExternalResourceEntity entity) {
        return new ExternalResourceResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getNodeId(),
                entity.getTaskId(),
                entity.getTitle(),
                entity.getUrl(),
                entity.getResourceType(),
                entity.getSort() != null ? entity.getSort() : 0,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
