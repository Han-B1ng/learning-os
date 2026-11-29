package com.learningos.workspace.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.RequestActorContext;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.dto.CreateWorkspaceRequest;
import com.learningos.workspace.dto.UpdateWorkspaceRequest;
import com.learningos.workspace.entity.WorkspaceEntity;
import com.learningos.workspace.mapper.WorkspaceMapper;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class WorkspaceService implements WorkspaceAccessApi {

    private final CurrentUserProvider currentUserProvider;
    private final UserIdentityApi userIdentityApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ActivityLogApi activityLogApi;
    private final WorkspaceMapper workspaceMapper;

    public WorkspaceService(
            CurrentUserProvider currentUserProvider,
            UserIdentityApi userIdentityApi,
            WorkflowStatusApi workflowStatusApi,
            ActivityLogApi activityLogApi,
            WorkspaceMapper workspaceMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.userIdentityApi = userIdentityApi;
        this.workflowStatusApi = workflowStatusApi;
        this.activityLogApi = activityLogApi;
        this.workspaceMapper = workspaceMapper;
    }

    @Transactional
    public WorkspaceResponse createWorkspace(CreateWorkspaceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        userIdentityApi.ensureUserExists(user);

        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setOwnerUserId(user.id());
        entity.setName(request.name().trim());
        entity.setIcon(request.icon());
        entity.setVersion(0L);
        workspaceMapper.insert(entity);

        workflowStatusApi.seedDefaultStatuses(entity.getId());
        activityLogApi.recordUserRestActivity(
                entity.getId(),
                user.id(),
                "workspace.created",
                "workspace",
                entity.getId(),
                Map.of("name", entity.getName())
        );
        return toResponse(entity);
    }

    public List<WorkspaceResponse> listWorkspaces() {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        return workspaceMapper.findActiveByOwner(user.id()).stream()
                .filter(ws -> RequestActorContext.get()
                        .map(actor -> actor.isWorkspaceAllowed(ws.getId()))
                        .orElse(true))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public WorkspaceResponse updateWorkspace(UUID workspaceId, UpdateWorkspaceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        WorkspaceEntity existing = workspaceMapper.findActiveByIdAndOwner(workspaceId, user.id());
        if (existing == null) {
            throw new ResourceNotFoundException("Workspace not found");
        }

        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Workspace version conflict; please reload and retry");
        }

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Workspace name must not be blank");
            }
            existing.setName(trimmed);
        }
        if (request.icon() != null) {
            existing.setIcon(request.icon());
        }

        int updatedRows = workspaceMapper.updateById(existing);
        if (updatedRows == 0) {
            throw new ConflictException("Workspace version conflict; please reload and retry");
        }

        WorkspaceEntity refreshed = workspaceMapper.findActiveByIdAndOwner(workspaceId, user.id());
        WorkspaceEntity result = refreshed != null ? refreshed : existing;
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "workspace.updated",
                "workspace",
                workspaceId,
                Map.of("name", result.getName())
        );
        return toResponse(result);
    }

    @Override
    public void requireOwnedWorkspace(UUID workspaceId, UUID userId) {
        RequestActorContext.get().ifPresent(actor -> {
            if (!actor.isWorkspaceAllowed(workspaceId)) {
                throw new ResourceNotFoundException("Workspace not found");
            }
        });
        WorkspaceEntity existing = workspaceMapper.findActiveByIdAndOwner(workspaceId, userId);
        if (existing == null) {
            throw new ResourceNotFoundException("Workspace not found");
        }
    }

    private WorkspaceResponse toResponse(WorkspaceEntity entity) {
        return new WorkspaceResponse(
                entity.getId(),
                entity.getName(),
                entity.getIcon(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
