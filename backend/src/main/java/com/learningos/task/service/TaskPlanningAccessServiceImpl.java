package com.learningos.task.service;

import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.task.api.TaskPlanningAccessApi;
import com.learningos.task.api.TaskPlanningSummary;
import com.learningos.task.mapper.TaskMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TaskPlanningAccessServiceImpl implements TaskPlanningAccessApi {

    private final TaskMapper taskMapper;

    public TaskPlanningAccessServiceImpl(TaskMapper taskMapper) {
        this.taskMapper = taskMapper;
    }

    @Override
    public TaskPlanningSummary requireActiveTaskInWorkspace(UUID taskId, UUID workspaceId) {
        TaskMapper.TaskPlanningRow row = taskMapper.findActivePlanningRowById(workspaceId, taskId);
        if (row == null) {
            throw new ResourceNotFoundException("Task not found in workspace");
        }
        return toSummary(row);
    }

    @Override
    public Map<UUID, TaskPlanningSummary> findActiveTasksByIds(UUID workspaceId, Collection<UUID> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> uniqueIds = new ArrayList<>(new LinkedHashSet<>(taskIds));
        List<TaskMapper.TaskPlanningRow> rows = taskMapper.findActivePlanningRowsByIds(workspaceId, uniqueIds);
        Map<UUID, TaskPlanningSummary> result = new LinkedHashMap<>();
        for (TaskMapper.TaskPlanningRow row : rows) {
            result.put(row.getId(), toSummary(row));
        }
        return result;
    }

    private static TaskPlanningSummary toSummary(TaskMapper.TaskPlanningRow row) {
        String issueKey = row.getIssuePrefix() + "-" + row.getTaskNumber();
        Instant completedAt = "done".equals(row.getStatusCategory()) ? row.getUpdatedAt() : null;
        return new TaskPlanningSummary(
                row.getId(),
                issueKey,
                row.getTitle(),
                row.getNodeId(),
                row.getNodeName(),
                row.getStatusCategory(),
                row.getStatusName(),
                row.getPriority(),
                row.getStartDate(),
                row.getDueDate(),
                completedAt,
                row.getDeletedAt()
        );
    }
}
