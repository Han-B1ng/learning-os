package com.learningos.task.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.RestoreTaskRequest;
import com.learningos.task.dto.TaskVersionRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.entity.TaskEntity;
import com.learningos.task.mapper.TaskKnowledgeLinkMapper;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskLinkedNodeResponse;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class TaskService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ActivityLogApi activityLogApi;
    private final TaskMapper taskMapper;
    private final TaskKnowledgeLinkMapper taskKnowledgeLinkMapper;

    public TaskService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            WorkflowStatusApi workflowStatusApi,
            ActivityLogApi activityLogApi,
            TaskMapper taskMapper,
            TaskKnowledgeLinkMapper taskKnowledgeLinkMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.activityLogApi = activityLogApi;
        this.taskMapper = taskMapper;
        this.taskKnowledgeLinkMapper = taskKnowledgeLinkMapper;
    }

    @Transactional
    public TaskResponse createTask(UUID workspaceId, CreateTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        UUID resolvedNodeId = request.nodeId();
        UUID parentTaskId = request.parentTaskId();

        if (parentTaskId != null) {
            // Row-lock parent task to prevent concurrent races violating single-level / no-Inbox-subtask invariants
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
            workflowStatusApi.requireStatusInWorkspace(statusId, workspaceId);
        } else {
            statusId = resolvedNodeId != null
                    ? workflowStatusApi.resolveAssignedTaskDefaultStatusId(workspaceId)
                    : workflowStatusApi.resolveInboxStatusId(workspaceId);
        }

        TaskEntity entity = new TaskEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setNodeId(resolvedNodeId);
        entity.setParentTaskId(parentTaskId);
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setStatusId(statusId);
        entity.setCustomFields(Map.of());
        entity.setSort(request.sort() != null ? request.sort() : 0);
        entity.setVersion(0L);
        taskMapper.insert(entity);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("title", entity.getTitle());
        if (resolvedNodeId != null) {
            summary.put("nodeId", resolvedNodeId.toString());
        }
        if (parentTaskId != null) {
            summary.put("parentTaskId", parentTaskId.toString());
        }
        activityLogApi.recordUserRestActivity(workspaceId, user.id(), "task.created", "task", entity.getId(), summary);

        return toResponse(entity);
    }

    public List<TaskResponse> listTasks(UUID workspaceId, UUID nodeId, UUID statusId, boolean includeInbox) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        return taskMapper.findActiveTasks(workspaceId, nodeId, statusId, includeInbox).stream()
                .map(this::toResponse)
                .toList();
    }

    public TaskDetailResponse getTaskDetail(UUID workspaceId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity task = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (task == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        List<TaskResponse> subtasks = taskMapper.findActiveSubtasks(workspaceId, taskId).stream()
                .map(this::toResponse)
                .toList();
        List<TaskLinkedNodeResponse> linkedNodes = taskKnowledgeLinkMapper.findActiveLinkedNodes(workspaceId, taskId)
                .stream()
                .map(row -> new TaskLinkedNodeResponse(row.getNodeId(), row.getNodeName(), row.getCreatedAt()))
                .toList();

        return new TaskDetailResponse(
                task.getId(),
                task.getWorkspaceId(),
                task.getNodeId(),
                task.getParentTaskId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatusId(),
                task.getSort(),
                task.getArchivedAt(),
                task.getDeletedAt(),
                task.getVersion(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                subtasks,
                linkedNodes
        );
    }

    @Transactional
    public TaskResponse updateTask(UUID workspaceId, UUID taskId, UpdateTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Task title must not be blank");
            }
            existing.setTitle(trimmed);
        }
        if (request.description() != null) {
            existing.setDescription(request.description());
        }
        if (request.statusId() != null) {
            workflowStatusApi.requireStatusInWorkspace(request.statusId(), workspaceId);
            existing.setStatusId(request.statusId());
        }
        if (request.sort() != null) {
            existing.setSort(request.sort());
        }

        int updatedRows = taskMapper.updateById(existing);
        if (updatedRows == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        TaskEntity refreshed = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        TaskEntity result = refreshed != null ? refreshed : existing;
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.updated",
                "task",
                taskId,
                Map.of("title", result.getTitle(), "statusId", result.getStatusId().toString())
        );
        return toResponse(result);
    }

    @Transactional
    public TaskResponse organizeTask(UUID workspaceId, UUID taskId, OrganizeTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        UUID targetParentTaskId = request.parentTaskId();
        if (targetParentTaskId != null && targetParentTaskId.equals(taskId)) {
            throw new ConflictException("Task cannot be its own parent");
        }

        // Acquire row locks in deterministic UUID order to prevent deadlocks and race conditions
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
        if (!Objects.equals(existing.getVersion(), request.version())) {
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

        UUID targetStatusId = request.statusId() != null ? request.statusId() : existing.getStatusId();
        if (request.statusId() != null) {
            workflowStatusApi.requireStatusInWorkspace(request.statusId(), workspaceId);
        }

        Instant now = Instant.now();
        int updatedRows = taskMapper.organizeTaskAtomic(
                taskId,
                workspaceId,
                targetNodeId,
                targetParentTaskId,
                targetStatusId,
                request.version(),
                now
        );
        if (updatedRows == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        // Remove any secondary link that now coincides with the task's new primary nodeId
        if (targetNodeId != null) {
            taskKnowledgeLinkMapper.deleteLink(workspaceId, taskId, targetNodeId);
        }

        // Cascade node_id update to all active subtasks in the same transaction when a parent task moves across nodes
        if (activeSubtaskCount > 0 && targetNodeId != null && !Objects.equals(existing.getNodeId(), targetNodeId)) {
            taskMapper.updateSubtasksNodeId(workspaceId, taskId, targetNodeId, now);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("nodeId", targetNodeId != null ? targetNodeId.toString() : null);
        summary.put("parentTaskId", targetParentTaskId != null ? targetParentTaskId.toString() : null);
        activityLogApi.recordUserRestActivity(workspaceId, user.id(), "task.organized", "task", taskId, summary);

        TaskEntity refreshed = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        return toResponse(refreshed);
    }

    @Transactional
    public TaskResponse archiveTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        Instant now = Instant.now();
        int updated = taskMapper.updateArchivedAtAtomic(taskId, workspaceId, now, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task.archived", "task", taskId, Map.of("title", existing.getTitle()));
        return toResponse(taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse unarchiveTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        Instant now = Instant.now();
        int updated = taskMapper.updateArchivedAtAtomic(taskId, workspaceId, null, request.version(), now);
        if (updated == 0) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "task.unarchived", "task", taskId, Map.of("title", existing.getTitle()));
        return toResponse(taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse trashTask(UUID workspaceId, UUID taskId, TaskVersionRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspaceForUpdate(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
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
        return toResponse(taskMapper.findAnyByIdAndWorkspace(taskId, workspaceId));
    }

    @Transactional
    public TaskResponse restoreTask(UUID workspaceId, UUID taskId, RestoreTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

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
            // Subtask restore: row-lock the active parent task and enforce parent-subtask same-node invariant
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
            // Top-level task restore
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

        return toResponse(taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId));
    }

    @Transactional
    public void permanentlyDeleteTask(UUID workspaceId, UUID taskId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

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
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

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
        taskKnowledgeLinkMapper.insertLink(workspaceId, taskId, nodeId, now);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task_link.created",
                "task",
                taskId,
                Map.of("nodeId", nodeId.toString())
        );

        return taskKnowledgeLinkMapper.findActiveLinkedNodes(workspaceId, taskId).stream()
                .filter(row -> row.getNodeId().equals(nodeId))
                .findFirst()
                .map(row -> new TaskLinkedNodeResponse(row.getNodeId(), row.getNodeName(), row.getCreatedAt()))
                .orElse(new TaskLinkedNodeResponse(nodeId, null, now));
    }

    @Transactional
    public void removeLinkedNode(UUID workspaceId, UUID taskId, UUID nodeId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity task = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (task == null) {
            throw new ResourceNotFoundException("Task not found");
        }

        int deleted = taskKnowledgeLinkMapper.deleteLink(workspaceId, taskId, nodeId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Task knowledge link not found");
        }

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task_link.deleted",
                "task",
                taskId,
                Map.of("nodeId", nodeId.toString())
        );
    }

    private TaskResponse toResponse(TaskEntity entity) {
        return new TaskResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getNodeId(),
                entity.getParentTaskId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getStatusId(),
                entity.getSort(),
                entity.getArchivedAt(),
                entity.getDeletedAt(),
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
