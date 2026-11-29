package com.learningos.workspace.controller;

import com.learningos.workspace.service.WorkspaceTrashService;
import com.learningos.workspace.vo.WorkspaceTrashResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Trash", description = "Workspace Trash listing for trashed knowledge nodes and tasks")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/trash")
public class WorkspaceTrashController {

    private final WorkspaceTrashService workspaceTrashService;

    public WorkspaceTrashController(WorkspaceTrashService workspaceTrashService) {
        this.workspaceTrashService = workspaceTrashService;
    }

    @Operation(summary = "List all trashed knowledge nodes and tasks in a workspace with parent/node active flags")
    @GetMapping
    public WorkspaceTrashResponse getWorkspaceTrash(@PathVariable UUID workspaceId) {
        return workspaceTrashService.getWorkspaceTrash(workspaceId);
    }
}
