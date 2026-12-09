package com.learningos.workflow.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.dto.CreateNodeWorkflowOverrideRequest;
import com.learningos.workflow.dto.UpdateWorkflowStatusRequest;
import com.learningos.workflow.dto.WorkflowMigrationPreviewRequest;
import com.learningos.workflow.vo.EffectiveWorkflowResponse;
import com.learningos.workflow.vo.WorkflowMigrationPreviewResponse;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class WorkflowStatusApplicationService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkflowStatusServiceImpl workflowStatusService;

    public WorkflowStatusApplicationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkflowStatusServiceImpl workflowStatusService
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workflowStatusService = workflowStatusService;
    }

    public List<WorkflowStatusResponse> listStatusesForCurrentUser(UUID workspaceId, boolean includeAllScopes) {
        requireOwnedWorkspace(workspaceId);
        return workflowStatusService.listByWorkspaceId(workspaceId, includeAllScopes).stream()
                .map(s -> new WorkflowStatusResponse(
                        s.id(), s.scopeNodeId(), s.name(), s.color(), s.category(), s.sort(), s.isDefault()))
                .toList();
    }

    public EffectiveWorkflowResponse getEffectiveWorkflowForCurrentUser(UUID workspaceId, UUID nodeId) {
        requireOwnedWorkspace(workspaceId);
        return workflowStatusService.resolveEffectiveWorkflow(workspaceId, nodeId);
    }

    @Transactional
    public EffectiveWorkflowResponse createNodeWorkflowOverrideForCurrentUser(
            UUID workspaceId,
            UUID nodeId,
            CreateNodeWorkflowOverrideRequest request
    ) {
        requireOwnedWorkspace(workspaceId);
        return workflowStatusService.createNodeWorkflowOverride(workspaceId, nodeId, request);
    }

    @Transactional
    public WorkflowStatusResponse updateWorkflowStatusForCurrentUser(
            UUID workspaceId,
            UUID statusId,
            UpdateWorkflowStatusRequest request
    ) {
        requireOwnedWorkspace(workspaceId);
        return workflowStatusService.updateWorkflowStatus(workspaceId, statusId, request);
    }

    public WorkflowMigrationPreviewResponse previewWorkflowMigrationForCurrentUser(
            UUID workspaceId,
            UUID nodeId,
            WorkflowMigrationPreviewRequest request
    ) {
        requireOwnedWorkspace(workspaceId);
        UUID targetNodeId = request != null ? request.targetNodeId() : null;
        return workflowStatusService.previewWorkflowMigration(workspaceId, nodeId, targetNodeId);
    }

    @Transactional
    public EffectiveWorkflowResponse deleteNodeWorkflowOverrideForCurrentUser(UUID workspaceId, UUID nodeId) {
        requireOwnedWorkspace(workspaceId);
        return workflowStatusService.deleteNodeWorkflowOverride(workspaceId, nodeId);
    }

    private void requireOwnedWorkspace(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
    }
}
