-- V002: Guarantee at most one default workflow status per workspace.
CREATE UNIQUE INDEX uq_workflow_statuses_workspace_default
    ON workflow_statuses (workspace_id)
    WHERE is_default;
