package com.learningos.task.service;

import com.learningos.task.api.TaskNodeCascadeApi;
import com.learningos.task.mapper.TaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class TaskNodeCascadeServiceImpl implements TaskNodeCascadeApi {

    private final TaskMapper taskMapper;

    public TaskNodeCascadeServiceImpl(TaskMapper taskMapper) {
        this.taskMapper = taskMapper;
    }

    @Override
    @Transactional
    public int trashActiveTasksInNodes(UUID workspaceId, List<UUID> nodeIds, Instant deletedAt) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return 0;
        }
        return taskMapper.trashActiveTasksInNodes(workspaceId, nodeIds, deletedAt);
    }

    @Override
    @Transactional
    public int restoreTrashedTasksInNodes(UUID workspaceId, List<UUID> nodeIds, Instant restoredAt) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return 0;
        }
        return taskMapper.restoreTrashedTasksInNodes(workspaceId, nodeIds, restoredAt);
    }

    @Override
    @Transactional
    public int permanentlyDeleteTasksInNodes(UUID workspaceId, List<UUID> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return 0;
        }
        int deletedSubtasks = taskMapper.deleteSubtasksInNodesPermanent(workspaceId, nodeIds);
        int deletedTasks = taskMapper.deleteTasksInNodesPermanent(workspaceId, nodeIds);
        // Safeguard: remap any remaining task in workspace still referencing a workflow status scoped to these deleted nodes
        taskMapper.remapStrayTasksFromDeletedScopes(workspaceId, nodeIds, Instant.now());
        return deletedSubtasks + deletedTasks;
    }
}
