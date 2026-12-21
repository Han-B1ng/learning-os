package com.learningos.task.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.activity.dto.CreateCommentRequest;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.text.MarkdownAppend;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.task.api.TaskQueryApi;
import com.learningos.task.dto.AddTaskDependencyRequest;
import com.learningos.task.dto.CreateTaskFromTemplateRequest;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.RestoreTaskRequest;
import com.learningos.task.dto.TaskVersionRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.entity.TaskEntity;
import com.learningos.task.mapper.TaskDependencyMapper;
import com.learningos.task.mapper.TaskKnowledgeLinkMapper;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.mapper.TaskViewRow;
import com.learningos.task.vo.TaskBriefResponse;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskLinkedNodeResponse;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class TaskService implements TaskQueryApi {

    private static final Set<String> ALLOWED_PRIORITIES = Set.of("urgent", "high", "medium", "low", "none");

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final TaskTemplateApi taskTemplateApi;
    private final ActivityLogApi activityLogApi;
    private final TaskMapper taskMapper;
    private final TaskKnowledgeLinkMapper taskKnowledgeLinkMapper;
    private final TaskDependencyMapper taskDependencyMapper;

    public TaskService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            WorkflowStatusApi workflowStatusApi,
            TaskTemplateApi taskTemplateApi,
            ActivityLogApi activityLogApi,
            TaskMapper taskMapper,
            TaskKnowledgeLinkMapper taskKnowledgeLinkMapper,
            TaskDependencyMapper taskDependencyMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.taskTemplateApi = taskTemplateApi;
        this.activityLogApi = activityLogApi;
        this.taskMapper = taskMapper;
        this.taskKnowledgeLinkMapper = taskKnowledgeLinkMapper;
        this.taskDependencyMapper = taskDependencyMapper;
    }

    @Transactional
    public TaskResponse createTask(UUID workspaceId, CreateTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        if (request.assigneeUserId() != null) {
            workspaceAccessApi.requireWorkspaceAssignee(workspaceId, user.id(), request.assigneeUserId());
        }
        String priority = normalizePriority(request.priority());
        validateDateRange(request.startDate(), request.dueDate());

        WorkspaceAccessApi.AllocatedTaskNumber allocated = workspaceAccessApi.allocateNextTaskNumber(workspaceId);

        UUID resolvedNodeId = request.nodeId();
        UUID parentTaskId = request.parentTaskId();

        if (parentTaskId != null) {
            TaskEntity parent = taskMapper.findActiveByIdAndWorkspaceForUpdate(parentTaskId, workspaceId);
            if (parent == null) {
                throw new ResourceNotFoundException("Parent task not found in workspace");
            }
            if (parent.getNodeId() == null) {
                throw new ConflictException("Inbox tasks cannot have subtasks");
            }
            if (parent.getParentTaskId() != null) {
                throw new ConflictException("Only one level of subtasks is allowed");
            }
            if (resolvedNodeId == null) {
                resolvedNodeId = parent.getNodeId();
            } else if (!resolvedNodeId.equals(parent.getNodeId())) {
                throw new ConflictException("Subtask must belong to the same knowledge node as its parent task");
            }
        } else if (resolvedNodeId != null) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(resolvedNodeId, workspaceId);
        }

        UUID statusId = request.statusId();
        if (statusId != null) {
            statusId = workflowStatusApi.alignStatusIdToNodeScope(workspaceId, statusId, resolvedNodeId);
        } else {
            statusId = resolvedNodeId != null
                    ? workflowStatusApi.resolveAssignedTaskDefaultStatusId(workspaceId, resolvedNodeId)
                    : workflowStatusApi.resolveInboxStatusId(workspaceId);
        }

        TaskEntity entity = new TaskEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setAssigneeUserId(request.assigneeUserId());
        entity.setTaskNumber(allocated.taskNumber());
        entity.setNodeId(resolvedNodeId);
        entity.setParentTaskId(parentTaskId);
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setStatusId(statusId);
        entity.setPriority(priority);
        entity.setStartDate(request.startDate());
        entity.setDueDate(request.dueDate());
        entity.setSnoozedUntil(request.snoozedUntil());
        entity.setCustomFields(Map.of());
        entity.setSort(request.sort() != null ? request.sort() : 0);
        entity.setVersion(0L);
        taskMapper.insert(entity);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("identifier", allocated.identifier());
        summary.put("title", entity.getTitle());
        if (resolvedNodeId != null) {
            summary.put("nodeId", resolvedNodeId.toString());
        }
        if (parentTaskId != null) {
            summary.put("parentTaskId", parentTaskId.toString());
        }
        activityLogApi.recordUserRestActivity(workspaceId, user.id(), "task.created", "task", entity.getId(), summary);

        return toResponse(taskMapper.findTaskViewById(entity.getId(), workspaceId));
    }

    @Transactional
    public TaskDetailResponse createTaskFromTemplate(UUID workspaceId, CreateTaskFromTemplateRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskTemplateView template = taskTemplateApi.requireTemplateInWorkspace(workspaceId, request.templateId());
        List<String> presetSubtasks = template.subtaskTitles() != null ? template.subtaskTitles() : List.of();
        if (request.nodeId() == null && !presetSubtasks.isEmpty()) {
            throw new ConflictException("Templates with subtasks require a target nodeId (Inbox tasks cannot have subtasks)");
        }
        if (request.nodeId() != null) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(request.nodeId(), workspaceId);
        }

        UUID statusId = request.statusId();
        if (statusId != null) {
            statusId = workflowStatusApi.alignStatusIdToNodeScope(workspaceId, statusId, request.nodeId());
        } else {
            statusId = request.nodeId() != null
                    ? workflowStatusApi.resolveAssignedTaskDefaultStatusId(workspaceId, request.nodeId())
                    : workflowStatusApi.resolveInboxStatusId(workspaceId);
        }

        String title = (request.title() != null && !request.title().isBlank())
                ? request.title().trim()
                : template.name();

        WorkspaceAccessApi.AllocatedTaskNumber mainAllocated = workspaceAccessApi.allocateNextTaskNumber(workspaceId);
        TaskEntity mainTask = new TaskEntity();
        mainTask.setWorkspaceId(workspaceId);
        mainTask.setTaskNumber(mainAllocated.taskNumber());
        mainTask.setNodeId(request.nodeId());
        mainTask.setParentTaskId(null);
        mainTask.setTitle(title);
        mainTask.setDescription(template.descriptionTemplate());
        mainTask.setStatusId(statusId);
        mainTask.setPriority(normalizePriority(template.defaultPriority()));
        mainTask.setCustomFields(Map.of());
        mainTask.setSort(0);
        mainTask.setVersion(0L);
        taskMapper.insert(mainTask);

        int sortIdx = 0;
        for (String subTitle : presetSubtasks) {
            WorkspaceAccessApi.AllocatedTaskNumber subAllocated = workspaceAccessApi.allocateNextTaskNumber(workspaceId);
            TaskEntity sub = new TaskEntity();
            sub.setWorkspaceId(workspaceId);
            sub.setTaskNumber(subAllocated.taskNumber());
            sub.setNodeId(request.nodeId());
            sub.setParentTaskId(mainTask.getId());
            sub.setTitle(subTitle);
            sub.setStatusId(statusId);
            sub.setPriority("none");
            sub.setCustomFields(Map.of());
            sub.setSort(sortIdx++);
            sub.setVersion(0L);
            taskMapper.insert(sub);
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.created_from_template",
                "task",
                mainTask.getId(),
                Map.of(
                        "identifier", mainAllocated.identifier(),
                        "title", mainTask.getTitle(),
                        "templateId", template.id().toString(),
                        "subtaskCount", presetSubtasks.size()
                )
        );
        return getTaskDetail(workspaceId, mainTask.getId());
    }

    @Override
    public List<TaskResponse> listDefaultActiveTasks(UUID workspaceId) {
        return listTasks(workspaceId, null, false, null, null, false, false, null);
    }

    public List<TaskResponse> listTasks(
            UUID workspaceId,
            UUID nodeId,
            boolean includeSubtree,
            UUID statusId,
            String priority,
            boolean includeInbox,
            boolean includeSnoozed,
            UUID assigneeUserId
    ) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceRead(workspaceId, user.id());
        String normalizedPriority = priority != null && !priority.isBlank() ? normalizePriority(priority) : null;

        return taskMapper.findActiveTaskViews(
                        workspaceId, nodeId, includeSubtree, statusId, normalizedPriority, includeInbox, includeSnoozed, assigneeUserId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public TaskDetailResponse getTaskDetail(UUID workspaceId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceRead(workspaceId, user.id());

        TaskViewRow task = taskMapper.findTaskViewById(taskId, workspaceId);
        if (task == null || task.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Task not found");
        }
        List<TaskResponse> subtasks = taskMapper.findActiveSubtaskViews(workspaceId, taskId).stream()
                .map(this::toResponse)
                .toList();
        List<TaskLinkedNodeResponse> linkedNodes = taskKnowledgeLinkMapper.findActiveLinkedNodes(workspaceId, taskId)
                .stream()
                .map(row -> new TaskLinkedNodeResponse(row.getNodeId(), row.getNodeName(), row.getCreatedAt()))
                .toList();
        List<TaskBriefResponse> blockedBy = taskDependencyMapper.findBlockedBy(workspaceId, taskId).stream()
                .map(this::toBrief)
                .toList();
        List<TaskBriefResponse> blocking = taskDependencyMapper.findBlocking(workspaceId, taskId).stream()
                .map(this::toBrief)
                .toList();

        return new TaskDetailResponse(
                task.getId(),
                task.getWorkspaceId(),
                task.getTaskNumber(),
                task.identifier(),
                task.getNodeId(),
                task.getNodeName(),
                task.getParentTaskId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatusId(),
                task.getPriority(),
                task.getStartDate(),
                task.getDueDate(),
                task.getSnoozedUntil(),
                task.isBlocked(),
                task.getSort(),
                task.getArchivedAt(),
                task.getDeletedAt(),
                task.getVersion(),
                task.getCreatedAt(),
                task.getAssigneeUserId(),
                task.getAssigneeDisplayName(),
                task.getUpdatedAt(),
                subtasks,
                linkedNodes,
                blockedBy,
                blocking
        );
    }

    @Transactional
    public ActivityLogResponse addComment(UUID workspaceId, UUID taskId, String body) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        String trimmedBody = CreateCommentRequest.normalizeBody(body);
        TaskViewRow task = taskMapper.findActiveTaskViewForShare(taskId, workspaceId);
        if (task == null) {
            throw new ResourceNotFoundException("Active task not found");
        }
        return activityLogApi.recordActivityReturning(
                workspaceId, user.id(), "task.commented", "task", taskId,
                Map.of("identifier", task.identifier(), "title", task.getTitle(), "body", trimmedBody)
        );
    }

    @Transactional
    public TaskResponse updateTask(UUID workspaceId, UUID taskId, UpdateTaskRequest request) {
        return updateTask(workspaceId, taskId, request, null);
    }

    @Transactional
    public TaskResponse appendDescription(UUID workspaceId, UUID taskId, String content, UUID statusId) {
        return updateTask(workspaceId, taskId, new UpdateTaskRequest(null, null, statusId, null, null), content);
    }

    private TaskResponse updateTask(UUID workspaceId, UUID taskId, UpdateTaskRequest request, String content) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        if (request.assigneeUserId() != null) {
            if (Boolean.TRUE.equals(request.clearAssignee())) {
                throw new IllegalArgumentException("Specify assigneeUserId or clearAssignee");
            }
            workspaceAccessApi.requireWorkspaceAssignee(workspaceId, user.id(), request.assigneeUserId());
        }
        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (request.version() != null && !Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        String title = existing.getTitle();
        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Task title must not be blank");
            }
            title = trimmed;
        }
        String description = request.description() != null ? request.description() : existing.getDescription();
        if (content != null) {
            description = MarkdownAppend.join(description, content);
        }
        UUID statusId = existing.getStatusId();
        if (request.statusId() != null) {
            statusId = workflowStatusApi.alignStatusIdToNodeScope(workspaceId, request.statusId(), existing.getNodeId());
        }
        String priority = request.priority() != null ? normalizePriority(request.priority()) : existing.getPriority();
        LocalDate startDate = request.startDate() != null ? request.startDate() : existing.getStartDate();
        LocalDate dueDate = request.dueDate() != null ? request.dueDate() : existing.getDueDate();
        validateDateRange(startDate, dueDate);

        Instant snoozedUntil = Boolean.TRUE.equals(request.clearSnooze())
                ? null
                : (request.snoozedUntil() != null ? request.snoozedUntil() : existing.getSnoozedUntil());
        int sort = request.sort() != null ? request.sort() : existing.getSort();

        UUID assignee = Boolean.TRUE.equals(request.clearAssignee()) ? null
                : (request.assigneeUserId() != null ? request.assigneeUserId() : existing.getAssigneeUserId());
        int updatedRows = taskMapper.updateTaskFieldsAtomic(
                taskId, workspaceId, title, description, statusId, priority,
                startDate, dueDate, snoozedUntil, assignee, sort, existing.getVersion(), Instant.now()
        );
        if (updatedRows == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        TaskViewRow refreshed = taskMapper.findTaskViewById(taskId, workspaceId);
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.updated",
                "task",
                taskId,
                Map.of("title", refreshed.getTitle(), "statusId", refreshed.getStatusId().toString())
        );
        return toResponse(refreshed);
    }

    @Transactional
    public TaskResponse organizeTask(UUID workspaceId, UUID taskId, OrganizeTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        UUID targetParentTaskId = request.parentTaskId();
        if (targetParentTaskId != null && targetParentTaskId.equals(taskId)) {
            throw new ConflictException("Task cannot be its own parent");
        }

        TaskEntity existing;
        TaskEntity parent = null;
        if (targetParentTaskId == null) {
            existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        } else if (taskId.compareTo(targetParentTaskId) < 0) {
            existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
            parent = taskMapper.findActiveByIdAndWorkspaceForUpdate(targetParentTaskId, workspaceId);
        } else {
            parent = taskMapper.findActiveByIdAndWorkspaceForUpdate(targetParentTaskId, workspaceId);
            existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        }

        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (request.version() != null && !Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        long activeSubtaskCount = taskMapper.countActiveSubtasks(workspaceId, taskId);
        UUID targetNodeId = request.nodeId();

        if (targetParentTaskId != null) {
            if (activeSubtaskCount > 0) {
                throw new ConflictException("Cannot attach a task with subtasks under another parent task");
            }
            if (parent == null) {
                throw new ResourceNotFoundException("Target parent task not found in workspace");
            }
            if (parent.getNodeId() == null) {
                throw new ConflictException("Inbox tasks cannot have subtasks");
            }
            if (parent.getParentTaskId() != null) {
                throw new ConflictException("Only one level of subtasks is allowed");
            }
            if (targetNodeId == null) {
                targetNodeId = parent.getNodeId();
            } else if (!targetNodeId.equals(parent.getNodeId())) {
                throw new ConflictException("Subtask must belong to the same knowledge node as its parent task");
            }
        } else {
            if (targetNodeId == null) {
                if (activeSubtaskCount > 0) {
                    throw new ConflictException("Cannot move a task with active subtasks back to Inbox");
                }
            } else {
                knowledgeNodeAccessApi.requireActiveNodeInWorkspace(targetNodeId, workspaceId);
            }
        }

        UUID targetStatusId;
        if (request.statusId() != null) {
            targetStatusId = workflowStatusApi.alignStatusIdToNodeScope(workspaceId, request.statusId(), targetNodeId);
        } else if (!Objects.equals(existing.getNodeId(), targetNodeId)) {
            targetStatusId = workflowStatusApi.alignStatusIdToNodeScope(workspaceId, existing.getStatusId(), targetNodeId);
        } else {
            targetStatusId = existing.getStatusId();
        }

        Instant now = Instant.now();
        int updatedRows = taskMapper.organizeTaskAtomic(
                taskId, workspaceId, targetNodeId, targetParentTaskId, targetStatusId, existing.getVersion(), now
        );
        if (updatedRows == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        if (targetNodeId != null) {
            taskKnowledgeLinkMapper.deleteLink(workspaceId, taskId, targetNodeId);
        }

        if (activeSubtaskCount > 0 && targetNodeId != null && !Objects.equals(existing.getNodeId(), targetNodeId)) {
            taskMapper.updateSubtasksNodeId(workspaceId, taskId, targetNodeId, now);
            for (TaskViewRow subtask : taskMapper.findActiveSubtaskViews(workspaceId, taskId)) {
                UUID alignedSubStatus = workflowStatusApi.alignStatusIdToNodeScope(
                        workspaceId, subtask.getStatusId(), targetNodeId);
                if (!Objects.equals(alignedSubStatus, subtask.getStatusId())) {
                    taskMapper.updateTaskStatusOnly(subtask.getId(), workspaceId, alignedSubStatus, now);
                }
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("nodeId", targetNodeId != null ? targetNodeId.toString() : null);
        summary.put("parentTaskId", targetParentTaskId != null ? targetParentTaskId.toString() : null);
        activityLogApi.recordUserRestActivity(workspaceId, user.id(), "task.organized", "task", taskId, summary);

        return toResponse(taskMapper.findTaskViewById(taskId, workspaceId));
    }

    @Transactional
    public TaskDetailResponse addDependency(UUID workspaceId, UUID blockedTaskId, AddTaskDependencyRequest request) {
        if (!addDependencyIfAbsent(workspaceId, blockedTaskId, request)) {
            throw new DuplicateKeyException("Task dependency already exists");
        }
        return getTaskDetail(workspaceId, blockedTaskId);
    }

    @Transactional
    public boolean addDependencyIfAbsent(UUID workspaceId, UUID blockedTaskId, AddTaskDependencyRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        UUID blockerTaskId = request.blockerTaskId();
        if (blockerTaskId.equals(blockedTaskId)) {
            throw new ConflictException("Task cannot block itself");
        }

        // Serialize dependency cycle checks within the workspace
        long lockKey = (workspaceId.getMostSignificantBits() ^ workspaceId.getLeastSignificantBits()) ^ 0x444550L;
        taskDependencyMapper.acquireWorkspaceDependencyLock(lockKey);

        if (taskMapper.findActiveByIdAndWorkspace(blockedTaskId, workspaceId) == null
                || taskMapper.findActiveByIdAndWorkspace(blockerTaskId, workspaceId) == null) {
            throw new ResourceNotFoundException("Task not found in workspace");
        }

        // Adding (blocker -> blocked) would create a cycle iff blocker is already reachable from blocked
        if (taskDependencyMapper.isReachable(workspaceId, blockedTaskId, blockerTaskId)) {
            throw new ConflictException("Dependency would create a cycle");
        }

        if (taskDependencyMapper.insertDependency(workspaceId, blockerTaskId, blockedTaskId, Instant.now()) == 0) {
            return false;
        }
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task_dependency.created",
                "task",
                blockedTaskId,
                Map.of("blockerTaskId", blockerTaskId.toString())
        );
        return true;
    }

    @Transactional
    public void removeDependency(UUID workspaceId, UUID blockedTaskId, UUID blockerTaskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        int deleted = taskDependencyMapper.deleteDependency(workspaceId, blockerTaskId, blockedTaskId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Task dependency not found");
        }
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task_dependency.deleted",
                "task",
                blockedTaskId,
                Map.of("blockerTaskId", blockerTaskId.toString())
        );
    }

    @Transactional
    public TaskResponse archiveTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (request.version() != null && !Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        Instant now = Instant.now();
        int updated = taskMapper.updateArchivedAtAtomic(taskId, workspaceId, now, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task.archived", "task", taskId, Map.of("title", existing.getTitle()));
        return toResponse(taskMapper.findTaskViewById(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse unarchiveTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (request.version() != null && !Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        Instant now = Instant.now();
        int updated = taskMapper.updateArchivedAtAtomic(taskId, workspaceId, null, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task.unarchived", "task", taskId, Map.of("title", existing.getTitle()));
        return toResponse(taskMapper.findTaskViewById(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse trashTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (request.version() != null && !Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        Instant now = Instant.now();
        int updated = taskMapper.trashTaskAtomic(taskId, workspaceId, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }
        int trashedSubtasks = taskMapper.trashSubtasks(workspaceId, taskId, now);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.trashed",
                "task",
                taskId,
                Map.of("title", existing.getTitle(), "trashedSubtasks", trashedSubtasks)
        );
        return toResponse(taskMapper.findTaskViewById(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse restoreTask(UUID workspaceId, UUID taskId, RestoreTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity trashed = taskMapper.findTrashedByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (trashed == null) {
            throw new ResourceNotFoundException("Trashed task not found");
        }
        if (!Objects.equals(trashed.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        UUID targetNodeId;
        long trashedSubtaskCount = 0;

        if (trashed.getParentTaskId() != null) {
            TaskEntity parent = taskMapper.findActiveByIdAndWorkspaceForUpdate(trashed.getParentTaskId(), workspaceId);
            if (parent == null) {
                throw new ConflictException("Parent task is in trash; restore the parent task first");
            }
            if (parent.getNodeId() == null) {
                throw new ConflictException("Inbox tasks cannot have subtasks");
            }
            if (request.targetNodeId() != null && !request.targetNodeId().equals(parent.getNodeId())) {
                throw new ConflictException("Subtask must belong to the same knowledge node as its parent task");
            }
            targetNodeId = parent.getNodeId();
        } else {
            if (request.targetNodeId() != null) {
                knowledgeNodeAccessApi.requireActiveNodeInWorkspace(request.targetNodeId(), workspaceId);
                targetNodeId = request.targetNodeId();
            } else if (trashed.getNodeId() != null) {
                if (!knowledgeNodeAccessApi.isActiveNodeInWorkspace(trashed.getNodeId(), workspaceId)) {
                    throw new ConflictException("Original knowledge node is in trash; restore the node first or provide a targetNodeId");
                }
                targetNodeId = trashed.getNodeId();
            } else {
                targetNodeId = null;
            }

            trashedSubtaskCount = taskMapper.countTrashedSubtasks(workspaceId, taskId);
            if (targetNodeId == null && trashedSubtaskCount > 0) {
                throw new ConflictException("Cannot restore a task with subtasks to Inbox; specify a targetNodeId");
            }
        }

        Instant now = Instant.now();
        int updated = taskMapper.restoreTaskAtomic(taskId, workspaceId, targetNodeId, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }
        if (targetNodeId != null) {
            taskKnowledgeLinkMapper.deleteLink(workspaceId, taskId, targetNodeId);
        }

        int restoredSubtasks = 0;
        if (trashed.getParentTaskId() == null && trashedSubtaskCount > 0 && targetNodeId != null) {
            restoredSubtasks = taskMapper.restoreTrashedSubtasks(workspaceId, taskId, targetNodeId, now);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("title", trashed.getTitle());
        summary.put("nodeId", targetNodeId != null ? targetNodeId.toString() : null);
        if (restoredSubtasks > 0) {
            summary.put("restoredSubtasks", restoredSubtasks);
        }
        activityLogApi.recordUserRestActivity(workspaceId, user.id(), "task.restored", "task", taskId, summary);

        return toResponse(taskMapper.findTaskViewById(taskId, workspaceId));
    }

    @Transactional
    public void permanentlyDeleteTask(UUID workspaceId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceAdmin(workspaceId, user.id());

        TaskEntity existing = taskMapper.findAnyByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }

        int deletedSubtasks = taskMapper.deleteSubtasksPermanent(workspaceId, taskId);
        taskMapper.deleteTaskPermanent(taskId, workspaceId);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.deleted",
                "task",
                taskId,
                Map.of("title", existing.getTitle(), "deletedSubtasks", deletedSubtasks)
        );
    }

    @Transactional
    public TaskLinkedNodeResponse addLinkedNode(UUID workspaceId, UUID taskId, LinkTaskNodeRequest request) {
        if (!addLinkedNodeIfAbsent(workspaceId, taskId, request)) {
            throw new DuplicateKeyException("Task node link already exists");
        }
        UUID nodeId = request.nodeId();
        return taskKnowledgeLinkMapper.findActiveLinkedNodes(workspaceId, taskId).stream()
                .filter(row -> row.getNodeId().equals(nodeId))
                .findFirst()
                .map(row -> new TaskLinkedNodeResponse(row.getNodeId(), row.getNodeName(), row.getCreatedAt()))
                .orElse(new TaskLinkedNodeResponse(nodeId, null, Instant.now()));
    }

    @Transactional
    public boolean addLinkedNodeIfAbsent(UUID workspaceId, UUID taskId, LinkTaskNodeRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity task = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (task == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        UUID nodeId = request.nodeId();
        knowledgeNodeAccessApi.requireActiveNodeInWorkspace(nodeId, workspaceId);

        if (nodeId.equals(task.getNodeId())) {
            throw new ConflictException("Knowledge node is already the primary node of this task");
        }

        Instant now = Instant.now();
        if (taskKnowledgeLinkMapper.insertLink(workspaceId, taskId, nodeId, now) == 0) {
            return false;
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task_link.created", "task", taskId, Map.of("nodeId", nodeId.toString()));

        return true;
    }

    @Transactional
    public void removeLinkedNode(UUID workspaceId, UUID taskId, UUID nodeId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());

        TaskEntity task = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (task == null) {
            throw new ResourceNotFoundException("Task not found");
        }

        int deleted = taskKnowledgeLinkMapper.deleteLink(workspaceId, taskId, nodeId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Task knowledge link not found");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task_link.deleted", "task", taskId, Map.of("nodeId", nodeId.toString()));
    }

    static String normalizePriority(String rawPriority) {
        if (rawPriority == null || rawPriority.isBlank()) {
            return "none";
        }
        String normalized = rawPriority.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_PRIORITIES.contains(normalized)) {
            throw new IllegalArgumentException("priority must be one of urgent, high, medium, low, none");
        }
        return normalized;
    }

    private static void validateDateRange(LocalDate startDate, LocalDate dueDate) {
        if (startDate != null && dueDate != null && startDate.isAfter(dueDate)) {
            throw new IllegalArgumentException("startDate must be on or before dueDate");
        }
    }

    private TaskResponse toResponse(TaskViewRow row) {
        return new TaskResponse(
                row.getId(),
                row.getWorkspaceId(),
                row.getTaskNumber(),
                row.identifier(),
                row.getNodeId(),
                row.getNodeName(),
                row.getParentTaskId(),
                row.getTitle(),
                row.getDescription(),
                row.getStatusId(),
                row.getPriority(),
                row.getStartDate(),
                row.getDueDate(),
                row.getSnoozedUntil(),
                row.isBlocked(),
                row.getSort(),
                row.getArchivedAt(),
                row.getDeletedAt(),
                row.getVersion(),
                row.getCreatedAt(),
                row.getAssigneeUserId(),
                row.getAssigneeDisplayName(),
                row.getUpdatedAt()
        );
    }

    private TaskBriefResponse toBrief(TaskDependencyMapper.TaskBriefRow row) {
        return new TaskBriefResponse(
                row.getId(),
                row.getIssuePrefix() + "-" + row.getTaskNumber(),
                row.getTitle(),
                row.getStatusId(),
                row.getStatusCategory()
        );
    }
}
