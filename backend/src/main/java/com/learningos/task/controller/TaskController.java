package com.learningos.task.controller;

import com.learningos.activity.dto.CreateCommentRequest;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.task.dto.AddTaskDependencyRequest;
import com.learningos.task.dto.CreateTaskFromTemplateRequest;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.RestoreTaskRequest;
import com.learningos.task.dto.TaskVersionRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskLinkedNodeResponse;
import com.learningos.task.vo.TaskResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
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

@Tag(name = "Tasks", description = "Tasks, subtasks, dependencies, templates, secondary links, and lifecycle")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "Record a Markdown learning progress comment on an active task")
    @PostMapping("/{taskId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ActivityLogResponse addTaskComment(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody CreateCommentRequest request
    ) {
        return taskService.addComment(workspaceId, taskId, request.body());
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

    @Operation(summary = "Create a main task and its preset single-level subtasks from a workspace template")
    @PostMapping("/from-template")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDetailResponse createTaskFromTemplate(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateTaskFromTemplateRequest request
    ) {
        return taskService.createTaskFromTemplate(workspaceId, request);
    }

    @Operation(summary = "List active tasks in a workspace with optional nodeId, includeSubtree, statusId, priority, includeInbox, and includeSnoozed filters")
    @GetMapping
    public List<TaskResponse> listTasks(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Optional knowledge node ID filter")
            @RequestParam(required = false) UUID nodeId,
            @Parameter(description = "When nodeId is set, include top-level tasks from all active descendant nodes (default false)")
            @RequestParam(defaultValue = "false") boolean includeSubtree,
            @Parameter(description = "Optional workflow status ID filter")
            @RequestParam(required = false) UUID statusId,
            @Parameter(description = "Optional priority filter (urgent, high, medium, low, none)")
            @RequestParam(required = false) String priority,
            @Parameter(description = "Include unassigned Inbox tasks when nodeId is not specified (default false)")
            @RequestParam(defaultValue = "false") boolean includeInbox,
            @Parameter(description = "Include tasks snoozed into the future (default false)")
            @RequestParam(defaultValue = "false") boolean includeSnoozed,
            @RequestParam(required = false) UUID assigneeUserId
    ) {
        return taskService.listTasks(workspaceId, nodeId, includeSubtree, statusId, priority, includeInbox, includeSnoozed, assigneeUserId);
    }

    @Operation(summary = "Get a single task together with subtasks, secondary linked nodes, and prerequisite dependencies")
    @GetMapping("/{taskId}")
    public TaskDetailResponse getTaskDetail(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId
    ) {
        return taskService.getTaskDetail(workspaceId, taskId);
    }

    @Operation(summary = "Update task metadata, dates, priority, snooze, or status with optimistic locking")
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

    @Operation(summary = "Add a prerequisite blocker dependency (blockerTaskId blocks taskId) with cycle detection")
    @PostMapping("/{taskId}/dependencies")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskDetailResponse addDependency(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody AddTaskDependencyRequest request
    ) {
        return taskService.addDependency(workspaceId, taskId, request);
    }

    @Operation(summary = "Remove a prerequisite blocker dependency")
    @DeleteMapping("/{taskId}/dependencies/{blockerTaskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeDependency(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @PathVariable UUID blockerTaskId
    ) {
        taskService.removeDependency(workspaceId, taskId, blockerTaskId);
    }

    @Operation(summary = "Archive a task (archived done tasks continue to count in graph stats; incomplete archived tasks are excluded)")
    @PostMapping("/{taskId}/archive")
    public TaskResponse archiveTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody TaskVersionRequest request
    ) {
        return taskService.archiveTask(workspaceId, taskId, request);
    }

    @Operation(summary = "Unarchive a previously archived task")
    @PostMapping("/{taskId}/unarchive")
    public TaskResponse unarchiveTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody TaskVersionRequest request
    ) {
        return taskService.unarchiveTask(workspaceId, taskId, request);
    }

    @Operation(summary = "Move a task (and its active subtasks) to Trash")
    @PostMapping("/{taskId}/trash")
    public TaskResponse trashTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody TaskVersionRequest request
    ) {
        return taskService.trashTask(workspaceId, taskId, request);
    }

    @Operation(summary = "Restore a trashed task (requires original node to be active or an explicit targetNodeId)")
    @PostMapping("/{taskId}/restore")
    public TaskResponse restoreTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody RestoreTaskRequest request
    ) {
        return taskService.restoreTask(workspaceId, taskId, request);
    }

    @Operation(summary = "Permanently delete a task, its subtasks, and its secondary links")
    @DeleteMapping("/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permanentlyDeleteTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId
    ) {
        taskService.permanentlyDeleteTask(workspaceId, taskId);
    }

    @Operation(summary = "Attach a secondary knowledge node reference to a task")
    @PostMapping("/{taskId}/links")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskLinkedNodeResponse addLinkedNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody LinkTaskNodeRequest request
    ) {
        return taskService.addLinkedNode(workspaceId, taskId, request);
    }

    @Operation(summary = "Remove a secondary knowledge node reference from a task")
    @DeleteMapping("/{taskId}/links/{nodeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeLinkedNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @PathVariable UUID nodeId
    ) {
        taskService.removeLinkedNode(workspaceId, taskId, nodeId);
    }
}
