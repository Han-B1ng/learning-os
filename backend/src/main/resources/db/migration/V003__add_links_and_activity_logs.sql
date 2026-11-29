-- V003: Intra-workspace knowledge links, task-knowledge secondary links, and activity logs
-- Naming conventions: snake_case tables/columns; idx_, uq_, fk_, ck_ constraints.
-- No hardcoded database roles; Supabase default privileges handle runtime grants.

-- Intra-workspace references between knowledge nodes (displayed as dashed links in graph; never affect task stats).
CREATE TABLE knowledge_links (
    id             UUID        PRIMARY KEY,
    workspace_id   UUID        NOT NULL,
    source_node_id UUID        NOT NULL,
    target_node_id UUID        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_knowledge_links_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id),
    CONSTRAINT fk_knowledge_links_source_same_workspace
        FOREIGN KEY (workspace_id, source_node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_knowledge_links_target_same_workspace
        FOREIGN KEY (workspace_id, target_node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_knowledge_links_no_self_link
        CHECK (source_node_id <> target_node_id),
    CONSTRAINT uq_knowledge_links_workspace_pair
        UNIQUE (workspace_id, source_node_id, target_node_id)
);

CREATE INDEX idx_knowledge_links_workspace_target
    ON knowledge_links (workspace_id, target_node_id);

-- Secondary associations from tasks to additional knowledge nodes within the same workspace.
-- Does not alter primary tasks.node_id ownership or graph statistics.
CREATE TABLE task_knowledge_links (
    workspace_id UUID        NOT NULL,
    task_id      UUID        NOT NULL,
    node_id      UUID        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_task_knowledge_links_pk
        PRIMARY KEY (workspace_id, task_id, node_id),
    CONSTRAINT fk_task_knowledge_links_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id),
    CONSTRAINT fk_task_knowledge_links_task_same_workspace
        FOREIGN KEY (workspace_id, task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_task_knowledge_links_node_same_workspace
        FOREIGN KEY (workspace_id, node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_task_knowledge_links_workspace_node
    ON task_knowledge_links (workspace_id, node_id);

-- Basic Activity History for tracing user and AI write operations (DOMAIN-AUDIT.md).
CREATE TABLE activity_logs (
    id            UUID        PRIMARY KEY,
    workspace_id  UUID        NOT NULL,
    actor_user_id UUID,
    actor_type    VARCHAR(16) NOT NULL,
    source        VARCHAR(32) NOT NULL,
    action        VARCHAR(80) NOT NULL,
    entity_type   VARCHAR(40) NOT NULL,
    entity_id     UUID        NOT NULL,
    summary       JSONB       NOT NULL DEFAULT '{}'::jsonb,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_activity_logs_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id),
    CONSTRAINT fk_activity_logs_actor_user
        FOREIGN KEY (actor_user_id) REFERENCES users (id),
    CONSTRAINT ck_activity_logs_actor_type
        CHECK (actor_type IN ('user', 'ai'))
);

CREATE INDEX idx_activity_logs_workspace_created_at
    ON activity_logs (workspace_id, created_at DESC, id DESC);
