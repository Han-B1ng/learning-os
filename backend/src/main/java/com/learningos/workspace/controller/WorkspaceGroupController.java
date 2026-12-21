package com.learningos.workspace.controller;

import com.learningos.workspace.dto.WorkspaceGroupRequests;
import com.learningos.workspace.service.CollaborationService;
import com.learningos.workspace.vo.WorkspaceGroupResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspace-groups")
public class WorkspaceGroupController {
    private final CollaborationService collaboration;

    public WorkspaceGroupController(CollaborationService collaboration) {
        this.collaboration = collaboration;
    }

    @GetMapping
    public List<WorkspaceGroupResponse> listWorkspaceGroups() {
        return collaboration.listGroups();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceGroupResponse createWorkspaceGroup(@Valid @RequestBody WorkspaceGroupRequests.Create request) {
        return collaboration.createGroup(request);
    }

    @PatchMapping("/{groupId}")
    public WorkspaceGroupResponse updateWorkspaceGroup(@PathVariable UUID groupId,
                                                        @Valid @RequestBody WorkspaceGroupRequests.Update request) {
        return collaboration.updateGroup(groupId, request);
    }

    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeWorkspaceGroup(@PathVariable UUID groupId) {
        collaboration.removeGroup(groupId);
    }
}
