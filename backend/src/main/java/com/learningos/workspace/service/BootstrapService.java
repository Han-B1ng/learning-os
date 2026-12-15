package com.learningos.workspace.service;

import com.learningos.identity.api.AuthSessionQueryApi;
import com.learningos.knowledge.api.KnowledgeTreeQueryApi;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.task.api.TaskInboxQueryApi;
import com.learningos.task.vo.InboxTaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.vo.BootstrapResponse;
import com.learningos.workspace.vo.SavedViewResponse;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class BootstrapService {

    private final AuthSessionQueryApi authSessionQueryApi;
    private final WorkspaceService workspaceService;
    private final SavedViewService savedViewService;
    private final KnowledgeTreeQueryApi knowledgeTreeQueryApi;
    private final TaskInboxQueryApi taskInboxQueryApi;
    private final WorkflowStatusApi workflowStatusApi;

    public BootstrapService(
            AuthSessionQueryApi authSessionQueryApi,
            WorkspaceService workspaceService,
            SavedViewService savedViewService,
            KnowledgeTreeQueryApi knowledgeTreeQueryApi,
            TaskInboxQueryApi taskInboxQueryApi,
            WorkflowStatusApi workflowStatusApi
    ) {
        this.authSessionQueryApi = authSessionQueryApi;
        this.workspaceService = workspaceService;
        this.savedViewService = savedViewService;
        this.knowledgeTreeQueryApi = knowledgeTreeQueryApi;
        this.taskInboxQueryApi = taskInboxQueryApi;
        this.workflowStatusApi = workflowStatusApi;
    }

    public BootstrapResponse loadBootstrap(UUID requestedWorkspaceId) {
        AuthSessionQueryApi.SessionSnapshot session = authSessionQueryApi.getCurrentSessionSnapshot();
        if (!session.authenticated() || session.user() == null) {
            return new BootstrapResponse(session, List.of(), null, null);
        }

        List<WorkspaceResponse> workspaces = workspaceService.listWorkspaces();
        if (workspaces.isEmpty()) {
            return new BootstrapResponse(session, List.of(), null, null);
        }

        UUID activeWorkspaceId = resolveActiveWorkspaceId(workspaces, requestedWorkspaceId);
        List<KnowledgeTreeNodeResponse> tree = knowledgeTreeQueryApi.getTree(activeWorkspaceId, false);
        List<InboxTaskResponse> inbox = taskInboxQueryApi.listDefaultInbox(activeWorkspaceId);
        List<SavedViewResponse> views = savedViewService.listViews(activeWorkspaceId);
        List<WorkflowStatusResponse> statuses = workflowStatusApi.listByWorkspaceId(activeWorkspaceId, true)
                .stream()
                .map(view -> new WorkflowStatusResponse(
                        view.id(),
                        view.scopeNodeId(),
                        view.name(),
                        view.color(),
                        view.category(),
                        view.sort(),
                        view.isDefault()
                ))
                .toList();

        return new BootstrapResponse(
                session,
                workspaces,
                activeWorkspaceId,
                new BootstrapResponse.WorkspaceBootstrapData(tree, inbox, views, statuses)
        );
    }

    private static UUID resolveActiveWorkspaceId(List<WorkspaceResponse> workspaces, UUID requestedWorkspaceId) {
        if (requestedWorkspaceId != null) {
            for (WorkspaceResponse workspace : workspaces) {
                if (requestedWorkspaceId.equals(workspace.id())) {
                    return requestedWorkspaceId;
                }
            }
        }
        return workspaces.get(0).id();
    }
}
