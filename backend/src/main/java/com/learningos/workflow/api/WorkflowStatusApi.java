package com.learningos.workflow.api;

import com.learningos.workflow.vo.EffectiveWorkflowResponse;

import java.util.List;
import java.util.UUID;

/**
 * Public interface of the workflow module for status seeding, lookup, scoped resolution, and validation.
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
     * Resolves the default status ID for a newly created task assigned to a knowledge node using workspace defaults.
     */
    UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId);

    /**
     * Resolves the default status ID for a newly created task assigned to {@code nodeId} using nearest-ancestor
     * effective workflow resolution (prefers {@code todo}, falling back to {@code backlog} / scope default).
     */
    UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId, UUID nodeId);

    /**
     * Verifies {@code statusId} belongs to {@code workspaceId} and aligns it by {@code category} to the effective
     * workflow of {@code targetNodeId} (or workspace defaults when {@code targetNodeId} is null).
     */
    UUID alignStatusIdToNodeScope(UUID workspaceId, UUID statusId, UUID targetNodeId);

    /**
     * Verifies that {@code statusId} belongs to {@code workspaceId}; throws
     * {@link com.learningos.common.web.ResourceNotFoundException} (HTTP 404) otherwise.
     */
    void requireStatusInWorkspace(UUID statusId, UUID workspaceId);

    /**
     * Returns a workflow status view by ID within a workspace, or {@code null} if not found.
     */
    WorkflowStatusView findStatusById(UUID workspaceId, UUID statusId);

    /**
     * Lists workspace default workflow statuses ({@code scope_node_id IS NULL}).
     */
    List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId);

    /**
     * Lists workflow statuses in a workspace; when {@code includeAllScopes} is {@code true}, returns both
     * workspace default and all node-scoped statuses.
     */
    List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId, boolean includeAllScopes);

    /**
     * Resolves the effective workflow for {@code nodeId} via nearest-ancestor inheritance.
     */
    EffectiveWorkflowResponse resolveEffectiveWorkflow(UUID workspaceId, UUID nodeId);
}
