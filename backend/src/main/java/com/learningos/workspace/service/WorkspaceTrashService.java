package com.learningos.workspace.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.mapper.WorkspaceTrashMapper;
import com.learningos.workspace.vo.TrashedNodeItem;
import com.learningos.workspace.vo.TrashedTaskItem;
import com.learningos.workspace.vo.WorkspaceTrashResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class WorkspaceTrashService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkspaceTrashMapper workspaceTrashMapper;

    public WorkspaceTrashService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkspaceTrashMapper workspaceTrashMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workspaceTrashMapper = workspaceTrashMapper;
    }

    public WorkspaceTrashResponse getWorkspaceTrash(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        List<TrashedNodeItem> nodes = workspaceTrashMapper.findTrashedNodes(workspaceId).stream()
                .map(row -> new TrashedNodeItem(
                        row.getId(),
                        row.getName(),
                        row.getParentId(),
                        row.isParentActive(),
                        row.getDeletedAt(),
                        row.getVersion()
                ))
                .toList();

        List<TrashedTaskItem> tasks = workspaceTrashMapper.findTrashedTasks(workspaceId).stream()
                .map(row -> new TrashedTaskItem(
                        row.getId(),
                        row.getTaskKey(),
                        row.getTitle(),
                        row.getPrimaryNodeId(),
                        row.getPrimaryNodeName(),
                        row.isPrimaryNodeActive(),
                        row.getDeletedAt(),
                        row.getVersion()
                ))
                .toList();

        return new WorkspaceTrashResponse(workspaceId, nodes, tasks);
    }
}
