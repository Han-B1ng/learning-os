package com.learningos.task.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.task.dto.CreateInboxTaskRequest;
import com.learningos.task.entity.TaskEntity;
import com.learningos.task.mapper.TaskMapper;
import com.learningos.task.vo.InboxTaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InboxService {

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

        TaskEntity entity = new TaskEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setNodeId(null);
        entity.setParentTaskId(null);
        entity.setTitle(request.title().trim());
        entity.setDescription(request.description());
        entity.setStatusId(statusId);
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
                Map.of("title", entity.getTitle(), "inbox", true)
        );
        return toResponse(entity);
    }

    public List<InboxTaskResponse> listInbox(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        return taskMapper.findActiveInboxByWorkspace(workspaceId).stream()
                .map(this::toResponse)
                .toList();
    }

    private InboxTaskResponse toResponse(TaskEntity entity) {
        return new InboxTaskResponse(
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
