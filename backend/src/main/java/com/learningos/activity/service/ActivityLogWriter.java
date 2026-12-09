package com.learningos.activity.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.activity.entity.ActivityLogEntity;
import com.learningos.activity.mapper.ActivityLogMapper;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.identity.RequestActor;
import com.learningos.common.identity.RequestActorContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

/**
 * Dedicated writer implementing {@link ActivityLogApi} with no dependency on workspace/knowledge/task modules.
 * Automatically attributes operations to AI / MCP + aiConnectionId when invoked inside an AI {@link RequestActorContext}.
 */
@Service
public class ActivityLogWriter implements ActivityLogApi {

    private final ActivityLogMapper activityLogMapper;
    private final ApplicationEventPublisher eventPublisher;

    public ActivityLogWriter(
            ActivityLogMapper activityLogMapper,
            ApplicationEventPublisher eventPublisher
    ) {
        this.activityLogMapper = activityLogMapper;
        this.eventPublisher = eventPublisher;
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
        recordActivityReturning(workspaceId, actorUserId, action, entityType, entityId, summary);
    }

    @Override
    @Transactional
    public ActivityLogResponse recordActivityReturning(
            UUID workspaceId,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> summary
    ) {
        RequestActor actor = RequestActorContext.get().orElse(null);

        ActivityLogEntity entity = new ActivityLogEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setActorUserId(actorUserId);
        if (actor != null && actor.isAiConnection()) {
            entity.setActorType("ai");
            entity.setSource(actor.source());
            entity.setAiConnectionId(actor.aiConnectionId());
        } else {
            entity.setActorType("user");
            entity.setSource("rest");
            entity.setAiConnectionId(null);
        }
        entity.setAction(action);
        entity.setEntityType(entityType);
        entity.setEntityId(entityId);
        entity.setSummary(summary != null ? summary : Map.of());
        entity.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        activityLogMapper.insert(entity);
        eventPublisher.publishEvent(new WorkspaceChangedEvent(
                workspaceId,
                entityType,
                entityId,
                action,
                entity.getSource(),
                entity.getCreatedAt()
        ));
        return ActivityLogResponse.fromEntity(entity);
    }

    @Override
    public java.util.List<ActivityLogResponse> listRecentTaskComments(UUID workspaceId, UUID taskId, int limit) {
        int clamped = Math.max(1, Math.min(limit, 50));
        return activityLogMapper.findPageByWorkspace(workspaceId, "task", taskId, null, null, clamped * 3).stream()
                .filter(e -> "task.commented".equals(e.getAction()))
                .limit(clamped)
                .map(ActivityLogResponse::fromEntity)
                .toList();
    }
}
