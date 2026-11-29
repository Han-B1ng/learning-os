package com.learningos.workflow.controller;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.dto.CreateTaskTemplateRequest;
import com.learningos.workspace.api.WorkspaceAccessApi;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Task Templates", description = "Reusable workspace learning task templates")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/templates")
public class TaskTemplateController {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final TaskTemplateApi taskTemplateApi;

    public TaskTemplateController(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            TaskTemplateApi taskTemplateApi
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.taskTemplateApi = taskTemplateApi;
    }

    @Operation(summary = "List task templates in a workspace")
    @GetMapping
    public List<TaskTemplateView> listTemplates(@PathVariable UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return taskTemplateApi.listByWorkspace(workspaceId);
    }

    @Operation(summary = "Create a learning task template")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskTemplateView createTemplate(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskTemplateRequest request
    ) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        return taskTemplateApi.createTemplate(
                workspaceId,
                request.name(),
                request.descriptionTemplate(),
                request.defaultPriority(),
                request.subtaskTitles(),
                request.sort()
        );
    }

    @Operation(summary = "Delete a learning task template")
    @DeleteMapping("/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable UUID workspaceId, @PathVariable UUID templateId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        taskTemplateApi.deleteTemplate(workspaceId, templateId);
    }
}
