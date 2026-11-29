package com.learningos.activity.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.activity.entity.ActivityLogEntity;
import com.learningos.activity.mapper.ActivityLogMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Dedicated writer implementing {@link ActivityLogApi} with no dependency on workspace/knowledge/task modules,
 * keeping module dependencies strictly acyclic.
 */
@Service
public class ActivityLogWriter implements ActivityLogApi {

    private final ActivityLogMapper activityLogMapper;

    public ActivityLogWriter(ActivityLogMapper activityLogMapper) {
        this.activityLogMapper = activityLogMapper;
    }

    @Override
    @Transactional
    public void recordUserRestActivity(
            UUID workspaceId,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> summary
    ) {
        ActivityLogEntity entity = new ActivityLogEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setActorUserId(actorUserId);
        entity.setActorType("user");
        entity.setSource("rest");
        entity.setAction(action);
        entity.setEntityType(entityType);
        entity.setEntityId(entityId);
        entity.setSummary(summary != null ? summary : Map.of());
        activityLogMapper.insert(entity);
    }
}
