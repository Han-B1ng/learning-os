package com.learningos.activity.service;

import com.learningos.activity.entity.ActivityLogEntity;
import com.learningos.activity.mapper.ActivityLogMapper;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.activity.vo.ActivityPageResponse;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ActivityService {

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final ActivityLogMapper activityLogMapper;

    public ActivityService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            ActivityLogMapper activityLogMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.activityLogMapper = activityLogMapper;
    }

    public ActivityPageResponse listActivities(UUID workspaceId, Integer limitParam, String cursor) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());

        int limit = limitParam == null ? DEFAULT_LIMIT : Math.max(1, Math.min(MAX_LIMIT, limitParam));
        Instant cursorCreatedAt = null;
        UUID cursorId = null;
        if (cursor != null && !cursor.isBlank()) {
            String[] parts = cursor.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor format");
            }
            try {
                cursorCreatedAt = Instant.parse(parts[0]);
                cursorId = UUID.fromString(parts[1]);
            } catch (RuntimeException ex) {
                throw new IllegalArgumentException("Invalid cursor value");
            }
        }

        List<ActivityLogEntity> rows = activityLogMapper.findPageByWorkspace(
                workspaceId, cursorCreatedAt, cursorId, limit + 1);

        boolean hasMore = rows.size() > limit;
        List<ActivityLogEntity> pageEntities = hasMore ? rows.subList(0, limit) : rows;
        List<ActivityLogResponse> items = pageEntities.stream()
                .map(this::toResponse)
                .toList();

        String nextCursor = null;
        if (hasMore && !pageEntities.isEmpty()) {
            ActivityLogEntity last = pageEntities.get(pageEntities.size() - 1);
            nextCursor = last.getCreatedAt().toString() + "|" + last.getId();
        }

        return new ActivityPageResponse(items, nextCursor, hasMore);
    }

    private ActivityLogResponse toResponse(ActivityLogEntity entity) {
        return new ActivityLogResponse(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getActorUserId(),
                entity.getAiConnectionId(),
                entity.getActorType(),
                entity.getSource(),
                entity.getAction(),
                entity.getEntityType(),
                entity.getEntityId(),
                entity.getSummary(),
                entity.getCreatedAt()
        );
    }
}
