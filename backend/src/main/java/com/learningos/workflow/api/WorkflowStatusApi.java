package com.learningos.workflow.api;

import java.util.List;
import java.util.UUID;

/**
 * Public interface of the workflow module for status seeding and status lookup.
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

    List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId);
}
