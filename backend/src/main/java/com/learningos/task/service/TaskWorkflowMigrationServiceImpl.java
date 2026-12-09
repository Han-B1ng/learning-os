package com.learningos.task.service;

import com.learningos.task.api.TaskWorkflowMigrationApi;
import com.learningos.task.mapper.TaskMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TaskWorkflowMigrationServiceImpl implements TaskWorkflowMigrationApi {

    private final TaskMapper taskMapper;

    public TaskWorkflowMigrationServiceImpl(TaskMapper taskMapper) {
        this.taskMapper = taskMapper;
    }

    @Override
    public Map<UUID, Long> countTasksByStatusIdInNodes(UUID workspaceId, List<UUID> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new LinkedHashMap<>();
        for (TaskMapper.StatusCountRow row : taskMapper.countTasksByStatusIdInNodes(workspaceId, nodeIds)) {
            if (row.getStatusId() != null) {
                counts.put(row.getStatusId(), row.getTaskCount());
            }
        }
        return counts;
    }

    @Override
    @Transactional
    public int migrateTaskStatusesInNodes(UUID workspaceId, List<UUID> nodeIds, Map<UUID, UUID> statusIdMapping) {
        if (nodeIds == null || nodeIds.isEmpty() || statusIdMapping == null || statusIdMapping.isEmpty()) {
            return 0;
        }
        Instant now = Instant.now();
        int totalUpdated = 0;
        for (Map.Entry<UUID, UUID> entry : statusIdMapping.entrySet()) {
            UUID fromStatusId = entry.getKey();
            UUID toStatusId = entry.getValue();
            if (fromStatusId == null || toStatusId == null || fromStatusId.equals(toStatusId)) {
                continue;
            }
            totalUpdated += taskMapper.migrateTaskStatusInNodes(workspaceId, nodeIds, fromStatusId, toStatusId, now);
        }
        return totalUpdated;
    }
}
