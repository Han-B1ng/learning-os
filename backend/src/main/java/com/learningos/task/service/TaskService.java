package com.learningos.task.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.entity.TaskEntity;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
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
    private final TaskMapper taskMapper;

    public TaskService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            WorkflowStatusApi workflowStatusApi,
            TaskMapper taskMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.taskMapper = taskMapper;
    }

    @Transactional
    public TaskResponse createTask(UUID workspaceId, CreateTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        UUID resolvedNodeId = request.nodeId();
        UUID parentTaskId = request.parentTaskId();

        if (parentTaskId != null) {
            TaskEntity parent = taskMapper.findActiveByIdAndWorkspace(parentTaskId, workspaceId);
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

        return new TaskDetailResponse(
                task.getId(),
                task.getWorkspaceId(),
                task.getNodeId(),
                task.getParentTaskId(),
                task.getTitle(),
                task.getDescription(),
                task.getStatusId(),
                task.getSort(),
                task.getVersion(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                subtasks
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
        return toResponse(refreshed != null ? refreshed : existing);
    }

    @Transactional
    public TaskResponse organizeTask(UUID workspaceId, UUID taskId, OrganizeTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        TaskEntity existing = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Task not found");
        }
        if (!Objects.equals(existing.getVersion(), request.version())) {
            throw new ConflictException("Task version conflict; please reload and retry");
        }

        long activeSubtaskCount = taskMapper.countActiveSubtasks(workspaceId, taskId);
        UUID targetParentTaskId = request.parentTaskId();
        UUID targetNodeId = request.nodeId();

        if (targetParentTaskId != null) {
            if (targetParentTaskId.equals(taskId)) {
                throw new ConflictException("Task cannot be its own parent");
            }
            if (activeSubtaskCount > 0) {
                throw new ConflictException("Cannot attach a task with subtasks under another parent task");
            }
            TaskEntity parent = taskMapper.findActiveByIdAndWorkspace(targetParentTaskId, workspaceId);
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

        // Cascade node_id update to all active subtasks in the same transaction when a parent task moves across nodes
        if (activeSubtaskCount > 0 && targetNodeId != null && !Objects.equals(existing.getNodeId(), targetNodeId)) {
            taskMapper.updateSubtasksNodeId(workspaceId, taskId, targetNodeId, now);
        }

        TaskEntity refreshed = taskMapper.findActiveByIdAndWorkspace(taskId, workspaceId);
        return toResponse(refreshed);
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
                entity.getVersion(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
