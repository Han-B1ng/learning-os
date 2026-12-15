package com.learningos.task.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.task.api.TaskInboxQueryApi;
import com.learningos.task.dto.CreateInboxTaskRequest;
import com.learningos.task.entity.TaskEntity;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.mapper.TaskViewRow;
import com.learningos.task.vo.InboxTaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InboxService implements TaskInboxQueryApi {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ActivityLogApi activityLogApi;
    private final TaskMapper taskMapper;

    public InboxService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkflowStatusApi workflowStatusApi,
            ActivityLogApi activityLogApi,
            TaskMapper taskMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.activityLogApi = activityLogApi;
        this.taskMapper = taskMapper;
    }

    @Transactional
    public InboxTaskResponse captureToInbox(UUID workspaceId, CreateInboxTaskRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        UUID statusId = workflowStatusApi.resolveInboxStatusId(workspaceId);
        WorkspaceAccessApi.AllocatedTaskNumber allocated = workspaceAccessApi.allocateNextTaskNumber(workspaceId);
        String priority = TaskService.normalizePriority(request.priority());

        TaskEntity entity = new TaskEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setTaskNumber(allocated.taskNumber());
        entity.setNodeId(null);
        entity.setParentTaskId(null);
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setStatusId(statusId);
        entity.setPriority(priority);
        entity.setSnoozedUntil(request.snoozedUntil());
        entity.setCustomFields(Map.of());
        entity.setSort(0);
        entity.setVersion(0L);
        taskMapper.insert(entity);

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.created",
                "task",
                entity.getId(),
                Map.of("identifier", allocated.identifier(), "title", entity.getTitle(), "inbox", true)
        );
        return toResponse(taskMapper.findTaskViewById(entity.getId(), workspaceId));
    }

    @Override
    public List<InboxTaskResponse> listDefaultInbox(UUID workspaceId) {
        return listInbox(workspaceId, false, null);
    }

    public List<InboxTaskResponse> listInbox(UUID workspaceId, boolean includeSnoozed, String priority) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        String normalizedPriority = priority != null && !priority.isBlank()
                ? TaskService.normalizePriority(priority)
                : null;

        return taskMapper.findActiveInboxViews(workspaceId, includeSnoozed, normalizedPriority).stream()
                .map(this::toResponse)
                .toList();
    }

    private InboxTaskResponse toResponse(TaskViewRow row) {
        return new InboxTaskResponse(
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
                row.getVersion(),
                row.getCreatedAt(),
                row.getUpdatedAt()
        );
    }
}
