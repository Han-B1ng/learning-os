package com.learningos.workspace.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.dto.CreateSavedViewRequest;
import com.learningos.workspace.dto.UpdateSavedViewRequest;
import com.learningos.workspace.entity.SavedViewEntity;
import com.learningos.workspace.mapper.SavedViewMapper;
import com.learningos.workspace.vo.SavedViewResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SavedViewService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final SavedViewMapper savedViewMapper;
    private final ApplicationEventPublisher eventPublisher;

    public SavedViewService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            SavedViewMapper savedViewMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.savedViewMapper = savedViewMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public SavedViewResponse createView(UUID workspaceId, CreateSavedViewRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        SavedViewEntity entity = new SavedViewEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setName(request.name().trim());
        entity.setIcon(request.icon());
        entity.setFilterConfig(request.filterConfig() != null ? request.filterConfig() : Map.of());
        entity.setDisplayConfig(request.displayConfig() != null ? request.displayConfig() : Map.of());
        entity.setSort(request.sort() != null ? request.sort() : 0);
        savedViewMapper.insert(entity);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "saved_view", entity.getId(), "saved_view.created"));

        return toResponse(entity);
    }

    public List<SavedViewResponse> listViews(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        return savedViewMapper.findByWorkspaceOrdered(workspaceId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public SavedViewResponse updateView(UUID workspaceId, UUID viewId, UpdateSavedViewRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        SavedViewEntity existing = savedViewMapper.findByIdAndWorkspace(viewId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Saved view not found");
        }
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Saved view name must not be blank");
            }
            existing.setName(trimmed);
        }
        if (request.icon() != null) {
            existing.setIcon(request.icon());
        }
        if (request.filterConfig() != null) {
            existing.setFilterConfig(request.filterConfig());
        }
        if (request.displayConfig() != null) {
            existing.setDisplayConfig(request.displayConfig());
        }
        if (request.sort() != null) {
            existing.setSort(request.sort());
        }
        savedViewMapper.updateById(existing);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "saved_view", viewId, "saved_view.updated"));

        SavedViewEntity refreshed = savedViewMapper.findByIdAndWorkspace(viewId, workspaceId);
        return toResponse(refreshed != null ? refreshed : existing);
    }

    @Transactional
    public void deleteView(UUID workspaceId, UUID viewId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        int deleted = savedViewMapper.deleteByIdAndWorkspace(viewId, workspaceId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Saved view not found");
        }
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "saved_view", viewId, "saved_view.deleted"));
    }

    private SavedViewResponse toResponse(SavedViewEntity entity) {
        return new SavedViewResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getName(),
                entity.getIcon(),
                entity.getFilterConfig() != null ? entity.getFilterConfig() : Map.of(),
                entity.getDisplayConfig() != null ? entity.getDisplayConfig() : Map.of(),
                entity.getSort() != null ? entity.getSort() : 0,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
