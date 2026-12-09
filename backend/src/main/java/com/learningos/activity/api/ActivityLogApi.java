package com.learningos.activity.api;

import com.learningos.activity.vo.ActivityLogResponse;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Public interface of the activity module for recording operational audit trails
 * inside the caller's business transaction.
 */
public interface ActivityLogApi {

    void recordUserRestActivity(
            UUID workspaceId,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> summary
    );

    ActivityLogResponse recordActivityReturning(
            UUID workspaceId,
            UUID actorUserId,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> summary
    );

    List<ActivityLogResponse> listRecentTaskComments(UUID workspaceId, UUID taskId, int limit);
}
