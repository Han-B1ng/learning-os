package com.learningos.workflow.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class WorkflowStatusApplicationService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkflowStatusApi workflowStatusApi;

    public WorkflowStatusApplicationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkflowStatusApi workflowStatusApi
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workflowStatusApi = workflowStatusApi;
    }

    public List<WorkflowStatusResponse> listStatusesForCurrentUser(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return workflowStatusApi.listByWorkspaceId(workspaceId).stream()
                .map(s -> new WorkflowStatusResponse(
                        s.id(), s.name(), s.color(), s.category(), s.sort(), s.isDefault()))
                .toList();
    }
}
