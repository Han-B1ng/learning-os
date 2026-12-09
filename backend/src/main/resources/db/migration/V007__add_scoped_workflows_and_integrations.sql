-- Learning OS V2 Wave 3: Scoped Workflows, Node-Scoped Task Templates & External Integrations

-- 1. Node-scoped task templates (node_id IS NULL => workspace global template)
ALTER TABLE task_templates ADD COLUMN node_id UUID;

ALTER TABLE task_templates
    ADD CONSTRAINT fk_task_templates_node_same_workspace
        FOREIGN KEY (workspace_id, node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE;

CREATE INDEX idx_task_templates_workspace_node
    ON task_templates (workspace_id, node_id, sort)
    WHERE node_id IS NOT NULL;

-- 2. Scoped workflow statuses (scope_node_id IS NULL => workspace default workflow)
ALTER TABLE workflow_statuses ADD COLUMN scope_node_id UUID;

ALTER TABLE workflow_statuses
    ADD CONSTRAINT fk_workflow_statuses_scope_node_same_workspace
        FOREIGN KEY (workspace_id, scope_node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE;

DROP INDEX uq_workflow_statuses_workspace_default;

CREATE UNIQUE INDEX uq_workflow_statuses_workspace_default
    ON workflow_statuses (workspace_id)
    WHERE is_default AND scope_node_id IS NULL;

CREATE UNIQUE INDEX uq_workflow_statuses_scope_node_default
    ON workflow_statuses (workspace_id, scope_node_id)
    WHERE is_default AND scope_node_id IS NOT NULL;

CREATE INDEX idx_workflow_statuses_workspace_scope_sort
    ON workflow_statuses (workspace_id, scope_node_id, sort);

-- 3. Encrypted external integrations (Notion one-way on-demand adapter)
CREATE TABLE workspace_integrations (
    id                      UUID         PRIMARY KEY,
    workspace_id            UUID         NOT NULL,
    provider                VARCHAR(32)  NOT NULL,
    auth_mode               VARCHAR(32)  NOT NULL DEFAULT 'internal_token',
    encrypted_credentials   TEXT         NOT NULL,
    masked_hint             VARCHAR(64)  NOT NULL,
    external_workspace_name VARCHAR(200),
    default_parent_page_id  VARCHAR(120),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_workspace_integrations_workspace_provider
        UNIQUE (workspace_id, provider),
    CONSTRAINT fk_workspace_integrations_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT ck_workspace_integrations_provider
        CHECK (provider IN ('notion')),
    CONSTRAINT ck_workspace_integrations_auth_mode
        CHECK (auth_mode IN ('internal_token', 'oauth'))
);

CREATE INDEX idx_workspace_integrations_workspace
    ON workspace_integrations (workspace_id, provider);
