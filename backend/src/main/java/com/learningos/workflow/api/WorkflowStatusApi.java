package com.learningos.workflow.api;

import java.util.List;
import java.util.UUID;

/**
 * Public interface of the workflow module for status seeding, lookup, and validation.
 */
public interface WorkflowStatusApi {

    /**
     * Seeds the 6 default workflow statuses for a newly created workspace (must run inside caller's transaction).
     */
    List<WorkflowStatusView> seedDefaultStatuses(UUID workspaceId);

    /**
     * Resolves the status ID to assign to a newly captured Inbox task:
     * prefers the workspace default status if its category is {@code backlog}, otherwise the first {@code backlog}
     * status by sort order, falling back to the workspace default status.
     */
    UUID resolveInboxStatusId(UUID workspaceId);

    /**
     * Resolves the default status ID for a newly created task assigned to a knowledge node:
     * prefers the first {@code todo} status by sort order, falling back to the workspace default status.
     */
    UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId);

    /**
     * Verifies that {@code statusId} belongs to {@code workspaceId}; throws
     * {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    void requireStatusInWorkspace(UUID statusId, UUID workspaceId);

    List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId);
}
