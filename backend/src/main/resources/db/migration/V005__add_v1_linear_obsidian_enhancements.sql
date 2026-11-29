-- V005: Linear x Obsidian V1 enhancements (DEC-031)
-- Naming conventions: snake_case tables/columns; idx_, uq_, fk_, ck_ constraints.
-- No hardcoded database roles; Supabase default privileges handle runtime grants.

-- 1. Workspace-scoped human-readable task numbering
ALTER TABLE workspaces
    ADD COLUMN issue_prefix     VARCHAR(12) NOT NULL DEFAULT 'LOS',
    ADD COLUMN next_task_number BIGINT      NOT NULL DEFAULT 1,
    ADD CONSTRAINT ck_workspaces_issue_prefix CHECK (issue_prefix ~ '^[A-Z0-9]{2,12}$'),
    ADD CONSTRAINT ck_workspaces_next_task_number CHECK (next_task_number >= 1);

ALTER TABLE tasks
    ADD COLUMN task_number   BIGINT,
    ADD COLUMN priority      VARCHAR(16) NOT NULL DEFAULT 'none',
    ADD COLUMN start_date    DATE,
    ADD COLUMN due_date      DATE,
    ADD COLUMN snoozed_until TIMESTAMPTZ;

-- Backfill task_number for any existing rows deterministically per workspace
WITH numbered AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY workspace_id ORDER BY created_at ASC, id ASC) AS rn
    FROM tasks
)
UPDATE tasks t
SET task_number = n.rn
FROM numbered n
WHERE t.id = n.id;

UPDATE workspaces w
SET next_task_number = COALESCE(
    (SELECT MAX(t.task_number) + 1 FROM tasks t WHERE t.workspace_id = w.id),
    1
);

ALTER TABLE tasks
    ALTER COLUMN task_number SET NOT NULL,
    ADD CONSTRAINT uq_tasks_workspace_task_number UNIQUE (workspace_id, task_number),
    ADD CONSTRAINT ck_tasks_priority CHECK (priority IN ('urgent', 'high', 'medium', 'low', 'none')),
    ADD CONSTRAINT ck_tasks_date_range CHECK (start_date IS NULL OR due_date IS NULL OR start_date <= due_date);

CREATE INDEX idx_tasks_workspace_priority
    ON tasks (workspace_id, priority)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_tasks_workspace_snoozed_until
    ON tasks (workspace_id, snoozed_until)
    WHERE deleted_at IS NULL AND snoozed_until IS NOT NULL;

-- 2. Knowledge node favorites and graph pinned coordinates
ALTER TABLE knowledge_nodes
    ADD COLUMN is_favorite BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN pinned_x    DOUBLE PRECISION,
    ADD COLUMN pinned_y    DOUBLE PRECISION;

-- 3. Intra-workspace task prerequisite dependencies (Blocked by / Blocking)
CREATE TABLE task_dependencies (
    workspace_id    UUID        NOT NULL,
    blocker_task_id UUID        NOT NULL,
    blocked_task_id UUID        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_task_dependencies_pk
        PRIMARY KEY (workspace_id, blocker_task_id, blocked_task_id),
    CONSTRAINT fk_task_dependencies_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id),
    CONSTRAINT fk_task_dependencies_blocker_same_workspace
        FOREIGN KEY (workspace_id, blocker_task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_task_dependencies_blocked_same_workspace
        FOREIGN KEY (workspace_id, blocked_task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_task_dependencies_no_self
        CHECK (blocker_task_id <> blocked_task_id)
);

CREATE INDEX idx_task_dependencies_workspace_blocked
    ON task_dependencies (workspace_id, blocked_task_id);

CREATE INDEX idx_task_dependencies_workspace_blocker
    ON task_dependencies (workspace_id, blocker_task_id);

-- 4. External learning resources (attached to a knowledge node and/or task)
CREATE TABLE external_resources (
    id            UUID          PRIMARY KEY,
    workspace_id  UUID          NOT NULL,
    node_id       UUID,
    task_id       UUID,
    title         VARCHAR(200)  NOT NULL,
    url           VARCHAR(2048) NOT NULL,
    resource_type VARCHAR(24)   NOT NULL DEFAULT 'link',
    sort          INTEGER       NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_external_resources_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_external_resources_node_same_workspace
        FOREIGN KEY (workspace_id, node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_external_resources_task_same_workspace
        FOREIGN KEY (workspace_id, task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_external_resources_type
        CHECK (resource_type IN ('note', 'link')),
    CONSTRAINT ck_external_resources_target
        CHECK (node_id IS NOT NULL OR task_id IS NOT NULL)
);

CREATE INDEX idx_external_resources_workspace_node
    ON external_resources (workspace_id, node_id, sort)
    WHERE node_id IS NOT NULL;

CREATE INDEX idx_external_resources_workspace_task
    ON external_resources (workspace_id, task_id, sort)
    WHERE task_id IS NOT NULL;

-- 5. Saved custom views
CREATE TABLE saved_views (
    id             UUID         PRIMARY KEY,
    workspace_id   UUID         NOT NULL,
    name           VARCHAR(120) NOT NULL,
    icon           VARCHAR(64),
    filter_config  JSONB        NOT NULL DEFAULT '{}'::jsonb,
    display_config JSONB        NOT NULL DEFAULT '{}'::jsonb,
    sort           INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_saved_views_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE
);

CREATE INDEX idx_saved_views_workspace_sort
    ON saved_views (workspace_id, sort, created_at);

-- 6. Learning task templates
CREATE TABLE task_templates (
    id                   UUID         PRIMARY KEY,
    workspace_id         UUID         NOT NULL,
    name                 VARCHAR(120) NOT NULL,
    description_template TEXT,
    default_priority     VARCHAR(16)  NOT NULL DEFAULT 'none',
    subtask_titles       JSONB        NOT NULL DEFAULT '[]'::jsonb,
    sort                 INTEGER      NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_task_templates_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT ck_task_templates_priority
        CHECK (default_priority IN ('urgent', 'high', 'medium', 'low', 'none'))
);

CREATE INDEX idx_task_templates_workspace_sort
    ON task_templates (workspace_id, sort, created_at);
