package com.learningos.workflow.controller;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Workflow Statuses", description = "Workspace workflow status queries")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/statuses")
public class WorkflowStatusController {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkflowStatusApi workflowStatusApi;

    public WorkflowStatusController(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkflowStatusApi workflowStatusApi
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workflowStatusApi = workflowStatusApi;
    }

    @Operation(summary = "List workflow statuses for a workspace ordered by sort ASC")
    @GetMapping
    public List<WorkflowStatusResponse> listStatuses(@PathVariable UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return workflowStatusApi.listByWorkspaceId(workspaceId).stream()
                .map(s -> new WorkflowStatusResponse(
                        s.id(), s.name(), s.color(), s.category(), s.sort(), s.isDefault()))
                .toList();
    }
}
