package com.learningos.workflow.controller;

import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.dto.CreateTaskTemplateRequest;
import com.learningos.workflow.service.TaskTemplateApplicationService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Task Templates", description = "Reusable workspace and node-scoped learning task templates")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class TaskTemplateController {

    private final TaskTemplateApplicationService taskTemplateService;

    public TaskTemplateController(TaskTemplateApplicationService taskTemplateService) {
        this.taskTemplateService = taskTemplateService;
    }

    @Operation(summary = "List task templates in a workspace or inherited by a knowledge node")
    @GetMapping("/templates")
    public List<TaskTemplateView> listTemplates(
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) UUID nodeId
    ) {
        return taskTemplateService.listTemplatesForCurrentUser(workspaceId, nodeId);
    }

    @Operation(summary = "List task templates in a workspace or inherited by a knowledge node (Wave 3 alias)")
    @GetMapping("/task-templates")
    public List<TaskTemplateView> listTaskTemplates(
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) UUID nodeId
    ) {
        return taskTemplateService.listTemplatesForCurrentUser(workspaceId, nodeId);
    }

    @Operation(summary = "Create a learning task template (workspace global or node-scoped)")
    @PostMapping("/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskTemplateView createTemplate(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskTemplateRequest request
    ) {
        return taskTemplateService.createTemplateForCurrentUser(workspaceId, request);
    }

    @Operation(summary = "Create a learning task template (Wave 3 alias)")
    @PostMapping("/task-templates")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskTemplateView createTaskTemplate(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskTemplateRequest request
    ) {
        return taskTemplateService.createTemplateForCurrentUser(workspaceId, request);
    }

    @Operation(summary = "Delete a learning task template")
    @DeleteMapping("/templates/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable UUID workspaceId, @PathVariable UUID templateId) {
        taskTemplateService.deleteTemplateForCurrentUser(workspaceId, templateId);
    }

    @Operation(summary = "Delete a learning task template (Wave 3 alias)")
    @DeleteMapping("/task-templates/{templateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTaskTemplate(@PathVariable UUID workspaceId, @PathVariable UUID templateId) {
        taskTemplateService.deleteTemplateForCurrentUser(workspaceId, templateId);
    }
}
