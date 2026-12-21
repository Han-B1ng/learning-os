package com.learningos.workspace.controller;

import com.learningos.workspace.dto.CreateWorkspaceRequest;
import com.learningos.workspace.dto.UpdateWorkspaceRequest;
import com.learningos.workspace.service.WorkspaceService;
import com.learningos.workspace.vo.WorkspaceResponse;
import com.learningos.workspace.vo.WorkspaceMemberResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Workspaces", description = "Personal and team workspace management")
@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @Operation(summary = "Create a workspace and seed its 6 default workflow statuses")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceResponse createWorkspace(@Valid @RequestBody CreateWorkspaceRequest request) {
        return workspaceService.createWorkspace(request);
    }

    @Operation(summary = "List active workspaces available to the current user")
    @GetMapping
    public List<WorkspaceResponse> listWorkspaces() {
        return workspaceService.listWorkspaces();
    }

    @GetMapping("/{workspaceId}/members")
    public List<WorkspaceMemberResponse> listWorkspaceMembers(@PathVariable UUID workspaceId) {
        return workspaceService.listWorkspaceMembers(workspaceId);
    }

    @Operation(summary = "Rename or update icon of a workspace with optimistic locking")
    @PatchMapping("/{workspaceId}")
    public WorkspaceResponse updateWorkspace(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody UpdateWorkspaceRequest request
    ) {
        return workspaceService.updateWorkspace(workspaceId, request);
    }
}
