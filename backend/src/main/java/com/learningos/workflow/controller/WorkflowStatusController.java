package com.learningos.workflow.controller;

import com.learningos.workflow.service.WorkflowStatusApplicationService;
import com.learningos.workflow.vo.WorkflowStatusResponse;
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

    private final WorkflowStatusApplicationService workflowStatusService;

    public WorkflowStatusController(WorkflowStatusApplicationService workflowStatusService) {
        this.workflowStatusService = workflowStatusService;
    }

    @Operation(summary = "List workflow statuses for a workspace ordered by sort ASC")
    @GetMapping
    public List<WorkflowStatusResponse> listStatuses(@PathVariable UUID workspaceId) {
        return workflowStatusService.listStatusesForCurrentUser(workspaceId);
    }
}
