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
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        return workflowStatusService.listByWorkspaceId(workspaceId, includeAllScopes).stream()
                .map(s -> new WorkflowStatusResponse(
                        s.id(), s.scopeNodeId(), s.name(), s.color(), s.category(), s.sort(), s.isDefault()))
                .toList();
    }

    public EffectiveWorkflowResponse getEffectiveWorkflowForCurrentUser(UUID workspaceId, UUID nodeId) {
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        return workflowStatusService.resolveEffectiveWorkflow(workspaceId, nodeId);
    }

    @Transactional
    public EffectiveWorkflowResponse createNodeWorkflowOverrideForCurrentUser(
            UUID workspaceId,
            UUID nodeId,
            CreateNodeWorkflowOverrideRequest request
    ) {
        requireWorkspaceAdmin(workspaceId);
        return workflowStatusService.createNodeWorkflowOverride(workspaceId, nodeId, request);
    }

    @Transactional
    public WorkflowStatusResponse updateWorkflowStatusForCurrentUser(
            UUID workspaceId,
            UUID statusId,
            UpdateWorkflowStatusRequest request
    ) {
        requireWorkspaceAdmin(workspaceId);
        return workflowStatusService.updateWorkflowStatus(workspaceId, statusId, request);
    }

    public WorkflowMigrationPreviewResponse previewWorkflowMigrationForCurrentUser(
            UUID workspaceId,
            UUID nodeId,
            WorkflowMigrationPreviewRequest request
    ) {
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        UUID targetNodeId = request != null ? request.targetNodeId() : null;
        return workflowStatusService.previewWorkflowMigration(workspaceId, nodeId, targetNodeId);
    }

    @Transactional
    public EffectiveWorkflowResponse deleteNodeWorkflowOverrideForCurrentUser(UUID workspaceId, UUID nodeId) {
        requireWorkspaceAdmin(workspaceId);
        return workflowStatusService.deleteNodeWorkflowOverride(workspaceId, nodeId);
    }

    private void requireWorkspaceAdmin(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceAdmin(workspaceId, user.id());
    }
}
