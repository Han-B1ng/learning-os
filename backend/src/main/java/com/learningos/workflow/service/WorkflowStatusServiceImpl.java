package com.learningos.workflow.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import com.learningos.workflow.entity.WorkflowStatusEntity;
import com.learningos.workflow.mapper.WorkflowStatusMapper;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WorkflowStatusServiceImpl implements WorkflowStatusApi {

    private record DefaultStatusSeed(String name, String color, String category, int sort, boolean isDefault) {
    }

    private static final List<DefaultStatusSeed> DEFAULT_SEEDS = List.of(
            new DefaultStatusSeed("Backlog", "#94a3b8", "backlog", 0, true),
            new DefaultStatusSeed("Todo", "#64748b", "todo", 1, false),
            new DefaultStatusSeed("In Progress", "#3b82f6", "in_progress", 2, false),
            new DefaultStatusSeed("Review", "#a855f7", "review", 3, false),
            new DefaultStatusSeed("Done", "#22c55e", "done", 4, false),
            new DefaultStatusSeed("Canceled", "#ef4444", "canceled", 5, false)
    );

    private final WorkflowStatusMapper workflowStatusMapper;
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;

    public WorkflowStatusServiceImpl(
            WorkflowStatusMapper workflowStatusMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi
    ) {
        this.workflowStatusMapper = workflowStatusMapper;
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
    }

    public List<WorkflowStatusResponse> listStatusesForCurrentUser(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return listByWorkspaceId(workspaceId).stream()
                .map(s -> new WorkflowStatusResponse(
                        s.id(), s.name(), s.color(), s.category(), s.sort(), s.isDefault()))
                .toList();
    }

    @Override
    @Transactional
    public List<WorkflowStatusView> seedDefaultStatuses(UUID workspaceId) {
        List<WorkflowStatusView> created = new ArrayList<>(DEFAULT_SEEDS.size());
        for (DefaultStatusSeed seed : DEFAULT_SEEDS) {
            WorkflowStatusEntity entity = new WorkflowStatusEntity();
            entity.setWorkspaceId(workspaceId);
            entity.setName(seed.name());
            entity.setColor(seed.color());
            entity.setCategory(seed.category());
            entity.setSort(seed.sort());
            entity.setIsDefault(seed.isDefault());
            workflowStatusMapper.insert(entity);
            created.add(toView(entity));
        }
        return created;
    }

    @Override
    public UUID resolveInboxStatusId(UUID workspaceId) {
        List<WorkflowStatusEntity> statuses = workflowStatusMapper.findByWorkspaceIdOrdered(workspaceId);
        // Prefer the workspace default status when its category is backlog
        for (WorkflowStatusEntity status : statuses) {
            if (Boolean.TRUE.equals(status.getIsDefault()) && "backlog".equals(status.getCategory())) {
                return status.getId();
            }
        }
        // Otherwise pick the first backlog-category status
        for (WorkflowStatusEntity status : statuses) {
            if ("backlog".equals(status.getCategory())) {
                return status.getId();
            }
        }
        // Fallback to any default status
        for (WorkflowStatusEntity status : statuses) {
            if (Boolean.TRUE.equals(status.getIsDefault())) {
                return status.getId();
            }
        }
        throw new IllegalStateException("Workspace has no workflow statuses configured");
    }

    @Override
    public UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId) {
        List<WorkflowStatusEntity> statuses = workflowStatusMapper.findByWorkspaceIdOrdered(workspaceId);
        for (WorkflowStatusEntity status : statuses) {
            if ("todo".equals(status.getCategory())) {
                return status.getId();
            }
        }
        return resolveInboxStatusId(workspaceId);
    }

    @Override
    public void requireStatusInWorkspace(UUID statusId, UUID workspaceId) {
        List<WorkflowStatusEntity> statuses = workflowStatusMapper.findByWorkspaceIdOrdered(workspaceId);
        boolean found = statuses.stream().anyMatch(s -> s.getId().equals(statusId));
        if (!found) {
            throw new ResourceNotFoundException("Workflow status not found in workspace");
        }
    }

    @Override
    public List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId) {
        return workflowStatusMapper.findByWorkspaceIdOrdered(workspaceId).stream()
                .map(this::toView)
                .toList();
    }

    private WorkflowStatusView toView(WorkflowStatusEntity entity) {
        return new WorkflowStatusView(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getName(),
                entity.getColor(),
                entity.getCategory(),
                entity.getSort(),
                Boolean.TRUE.equals(entity.getIsDefault())
        );
    }
}
