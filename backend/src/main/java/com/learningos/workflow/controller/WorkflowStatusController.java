package com.learningos.workflow.controller;

import com.learningos.workflow.dto.CreateNodeWorkflowOverrideRequest;
import com.learningos.workflow.dto.UpdateWorkflowStatusRequest;
import com.learningos.workflow.dto.WorkflowMigrationPreviewRequest;
import com.learningos.workflow.service.WorkflowStatusApplicationService;
import com.learningos.workflow.vo.EffectiveWorkflowResponse;
import com.learningos.workflow.vo.WorkflowMigrationPreviewResponse;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Workflow Statuses", description = "Workspace and node-scoped workflow status management")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class WorkflowStatusController {

    private final WorkflowStatusApplicationService workflowStatusService;

    public WorkflowStatusController(WorkflowStatusApplicationService workflowStatusService) {
        this.workflowStatusService = workflowStatusService;
    }

    @Operation(summary = "List workflow statuses for a workspace (legacy alias)")
    @GetMapping("/statuses")
    public List<WorkflowStatusResponse> listStatuses(
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "false") boolean includeAllScopes
    ) {
        return workflowStatusService.listStatusesForCurrentUser(workspaceId, includeAllScopes);
    }

    @Operation(summary = "List workflow statuses for a workspace (default scope or all scopes)")
    @GetMapping("/workflow-statuses")
    public List<WorkflowStatusResponse> listWorkflowStatuses(
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "false") boolean includeAllScopes
    ) {
        return workflowStatusService.listStatusesForCurrentUser(workspaceId, includeAllScopes);
    }

    @Operation(summary = "Update a workflow status name, color, or sort order (category is immutable)")
    @PatchMapping("/workflow-statuses/{statusId}")
    public WorkflowStatusResponse updateWorkflowStatus(
            @PathVariable UUID workspaceId,
            @PathVariable UUID statusId,
            @Valid @RequestBody UpdateWorkflowStatusRequest request
    ) {
        return workflowStatusService.updateWorkflowStatusForCurrentUser(workspaceId, statusId, request);
    }

    @Operation(summary = "Resolve the effective workflow for a knowledge node via nearest-ancestor inheritance")
    @GetMapping("/nodes/{nodeId}/effective-workflow")
    public EffectiveWorkflowResponse getEffectiveWorkflow(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId
    ) {
        return workflowStatusService.getEffectiveWorkflowForCurrentUser(workspaceId, nodeId);
    }

    @Operation(summary = "Enable a direct 6-category workflow override on a knowledge node and migrate governed tasks")
    @PostMapping("/nodes/{nodeId}/workflow-override")
    @ResponseStatus(HttpStatus.CREATED)
    public EffectiveWorkflowResponse createNodeWorkflowOverride(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody(required = false) CreateNodeWorkflowOverrideRequest request
    ) {
        return workflowStatusService.createNodeWorkflowOverrideForCurrentUser(workspaceId, nodeId, request);
    }

    @Operation(summary = "Preview category-based task status migration before removing a node workflow override or changing scope")
    @PostMapping("/nodes/{nodeId}/workflow-migration-preview")
    public WorkflowMigrationPreviewResponse previewWorkflowMigration(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @RequestBody(required = false) WorkflowMigrationPreviewRequest request
    ) {
        return workflowStatusService.previewWorkflowMigrationForCurrentUser(workspaceId, nodeId, request);
    }

    @Operation(summary = "Remove a node workflow override and migrate governed tasks back to the inherited workflow")
    @DeleteMapping("/nodes/{nodeId}/workflow-override")
    public EffectiveWorkflowResponse deleteNodeWorkflowOverride(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId
    ) {
        return workflowStatusService.deleteNodeWorkflowOverrideForCurrentUser(workspaceId, nodeId);
    }
}
