package com.learningos.workflow.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.dto.CreateTaskTemplateRequest;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TaskTemplateApplicationService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final TaskTemplateApi taskTemplateApi;

    public TaskTemplateApplicationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            TaskTemplateApi taskTemplateApi
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.taskTemplateApi = taskTemplateApi;
    }

    public List<TaskTemplateView> listTemplatesForCurrentUser(UUID workspaceId, UUID nodeId) {
        requireOwnedWorkspace(workspaceId);
        if (nodeId != null) {
            return taskTemplateApi.listEffectiveForNode(workspaceId, nodeId);
        }
        return taskTemplateApi.listByWorkspace(workspaceId);
    }

    @Transactional
    public TaskTemplateView createTemplateForCurrentUser(UUID workspaceId, CreateTaskTemplateRequest request) {
        requireOwnedWorkspace(workspaceId);
        return taskTemplateApi.createTemplate(
                workspaceId,
                request.nodeId(),
                request.name(),
                request.descriptionTemplate(),
                request.defaultPriority(),
                request.subtaskTitles(),
                request.sort()
        );
    }

    @Transactional
    public void deleteTemplateForCurrentUser(UUID workspaceId, UUID templateId) {
        requireOwnedWorkspace(workspaceId);
        taskTemplateApi.deleteTemplate(workspaceId, templateId);
    }

    private void requireOwnedWorkspace(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
    }
}
