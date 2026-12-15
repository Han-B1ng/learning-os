package com.learningos.workspace.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.RequestActorContext;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.dto.CreateWorkspaceRequest;
import com.learningos.workspace.dto.UpdateWorkspaceRequest;
import com.learningos.workspace.entity.WorkspaceEntity;
import com.learningos.workspace.mapper.WorkspaceMapper;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class WorkspaceService implements WorkspaceAccessApi {

    private static final Pattern ISSUE_PREFIX_PATTERN = Pattern.compile("^[A-Z0-9]{2,12}$");
    private static final int MAX_OWNERSHIP_CACHE_ENTRIES = 2048;
    private static final long OWNERSHIP_CACHE_TTL_NANOS = Duration.ofSeconds(60).toNanos();

    private final CurrentUserProvider currentUserProvider;
    private final UserIdentityApi userIdentityApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final TaskTemplateApi taskTemplateApi;
    private final ActivityLogApi activityLogApi;
    private final WorkspaceMapper workspaceMapper;
    private final ConcurrentHashMap<WorkspaceOwnerKey, Long> ownershipCache = new ConcurrentHashMap<>();

    private record WorkspaceOwnerKey(UUID workspaceId, UUID userId) {
    }

    public WorkspaceService(
            CurrentUserProvider currentUserProvider,
            UserIdentityApi userIdentityApi,
            WorkflowStatusApi workflowStatusApi,
            TaskTemplateApi taskTemplateApi,
            ActivityLogApi activityLogApi,
            WorkspaceMapper workspaceMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.userIdentityApi = userIdentityApi;
        this.workflowStatusApi = workflowStatusApi;
        this.taskTemplateApi = taskTemplateApi;
        this.activityLogApi = activityLogApi;
        this.workspaceMapper = workspaceMapper;
    }

    @Transactional
    public WorkspaceResponse createWorkspace(CreateWorkspaceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        userIdentityApi.ensureUserExists(user);

        String issuePrefix = normalizeIssuePrefix(request.issuePrefix());

        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setOwnerUserId(user.id());
        entity.setName(request.name().trim());
        entity.setIcon(request.icon());
        entity.setIssuePrefix(issuePrefix);
        entity.setNextTaskNumber(1L);
        entity.setVersion(0L);
        workspaceMapper.insert(entity);

        workflowStatusApi.seedDefaultStatuses(entity.getId());
        taskTemplateApi.seedDefaultTemplates(entity.getId());
        activityLogApi.recordUserRestActivity(
                entity.getId(),
                user.id(),
                "workspace.created",
                "workspace",
                entity.getId(),
                Map.of("name", entity.getName(), "issuePrefix", issuePrefix)
        );
        cacheOwnership(entity.getId(), user.id());
        return toResponse(entity);
    }

    public List<WorkspaceResponse> listWorkspaces() {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        List<WorkspaceEntity> owned = workspaceMapper.findActiveByOwner(user.id());
        for (WorkspaceEntity ws : owned) {
            cacheOwnership(ws.getId(), user.id());
        }
        return owned.stream()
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
        evictOwnership(workspaceId, user.id());
        return toResponse(result);
    }

    @Override
    public void requireOwnedWorkspace(UUID workspaceId, UUID userId) {
        RequestActorContext.get().ifPresent(actor -> {
            if (!actor.isWorkspaceAllowed(workspaceId)) {
                throw new ResourceNotFoundException("Workspace not found");
            }
        });
        if (isOwnershipCached(workspaceId, userId)) {
            return;
        }
        WorkspaceEntity existing = workspaceMapper.findActiveByIdAndOwner(workspaceId, userId);
        if (existing == null) {
            throw new ResourceNotFoundException("Workspace not found");
        }
        cacheOwnership(workspaceId, userId);
    }

    public void evictOwnership(UUID workspaceId, UUID userId) {
        if (workspaceId != null && userId != null) {
            ownershipCache.remove(new WorkspaceOwnerKey(workspaceId, userId));
        } else if (workspaceId != null) {
            ownershipCache.keySet().removeIf(k -> workspaceId.equals(k.workspaceId()));
        }
    }

    private boolean isOwnershipCached(UUID workspaceId, UUID userId) {
        WorkspaceOwnerKey key = new WorkspaceOwnerKey(workspaceId, userId);
        Long expiresAt = ownershipCache.get(key);
        if (expiresAt == null) {
            return false;
        }
        if (System.nanoTime() <= expiresAt) {
            return true;
        }
        ownershipCache.remove(key, expiresAt);
        return false;
    }

    private void cacheOwnership(UUID workspaceId, UUID userId) {
        long now = System.nanoTime();
        if (ownershipCache.size() >= MAX_OWNERSHIP_CACHE_ENTRIES) {
            ownershipCache.entrySet().removeIf(e -> now > e.getValue());
            if (ownershipCache.size() >= MAX_OWNERSHIP_CACHE_ENTRIES) {
                ownershipCache.clear();
            }
        }
        ownershipCache.put(new WorkspaceOwnerKey(workspaceId, userId), now + OWNERSHIP_CACHE_TTL_NANOS);
    }

    @Override
    public AllocatedTaskNumber allocateNextTaskNumber(UUID workspaceId) {
        WorkspaceMapper.AllocatedTaskNumberRow row = workspaceMapper.allocateNextTaskNumber(workspaceId);
        if (row == null) {
            throw new ResourceNotFoundException("Workspace not found");
        }
        return new AllocatedTaskNumber(row.getIssuePrefix(), row.getTaskNumber());
    }

    @Override
    @Transactional
    public UUID createDefaultPersonalWorkspace(UUID ownerUserId) {
        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setOwnerUserId(ownerUserId);
        entity.setName("个人学习空间");
        entity.setIcon("book");
        entity.setIssuePrefix("LOS");
        entity.setNextTaskNumber(1L);
        entity.setVersion(0L);
        workspaceMapper.insert(entity);

        workflowStatusApi.seedDefaultStatuses(entity.getId());
        taskTemplateApi.seedDefaultTemplates(entity.getId());
        activityLogApi.recordUserRestActivity(
                entity.getId(),
                ownerUserId,
                "workspace.created",
                "workspace",
                entity.getId(),
                Map.of("name", entity.getName(), "issuePrefix", "LOS")
        );
        return entity.getId();
    }

    private String normalizeIssuePrefix(String rawPrefix) {
        if (rawPrefix == null || rawPrefix.isBlank()) {
            return "LOS";
        }
        String normalized = rawPrefix.trim().toUpperCase(Locale.ROOT);
        if (!ISSUE_PREFIX_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("issuePrefix must match ^[A-Z0-9]{2,12}$");
        }
        return normalized;
    }

    private WorkspaceResponse toResponse(WorkspaceEntity entity) {
        return new WorkspaceResponse(
                entity.getId(),
                entity.getName(),
                entity.getIcon(),
                entity.getIssuePrefix(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
