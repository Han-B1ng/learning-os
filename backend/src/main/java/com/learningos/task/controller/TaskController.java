package com.learningos.task.controller;

import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

@Tag(name = "Tasks", description = "Tasks, single-level subtasks, and node organization")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "Create an assigned task, subtask, or Inbox task")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse createTask(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskRequest request
    ) {
        return taskService.createTask(workspaceId, request);
    }

    @Operation(summary = "List active tasks in a workspace with optional nodeId, statusId, and includeInbox filters")
    @GetMapping
    public List<TaskResponse> listTasks(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Optional knowledge node ID filter")
            @RequestParam(required = false) UUID nodeId,
            @Parameter(description = "Optional workflow status ID filter")
            @RequestParam(required = false) UUID statusId,
            @Parameter(description = "Include unassigned Inbox tasks when nodeId is not specified (default false)")
            @RequestParam(defaultValue = "false") boolean includeInbox
    ) {
        return taskService.listTasks(workspaceId, nodeId, statusId, includeInbox);
    }

    @Operation(summary = "Get a single task together with its active subtasks")
    @GetMapping("/{taskId}")
    public TaskDetailResponse getTaskDetail(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId
    ) {
        return taskService.getTaskDetail(workspaceId, taskId);
    }

    @Operation(summary = "Update task metadata or workflow status with optimistic locking")
    @PatchMapping("/{taskId}")
    public TaskResponse updateTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest request
    ) {
        return taskService.updateTask(workspaceId, taskId, request);
    }

    @Operation(summary = "Assign an Inbox task to a node, move a parent task across nodes (cascading subtasks), or change parentTaskId")
    @PostMapping("/{taskId}/organize")
    public TaskResponse organizeTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody OrganizeTaskRequest request
    ) {
        return taskService.organizeTask(workspaceId, taskId, request);
    }
}
