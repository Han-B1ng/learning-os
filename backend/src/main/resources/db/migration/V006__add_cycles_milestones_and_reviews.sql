-- V006: V2 Wave 2 - Cycles, Milestones, and independent learning review & Feynman records
-- Naming conventions: snake_case tables/columns; idx_, uq_, fk_, ck_ constraints.
-- No hardcoded database roles; Supabase default privileges handle runtime grants.

-- 1. Learning Cycles (time-boxed cross-section planning sprints)
CREATE TABLE learning_cycles (
    id           UUID         PRIMARY KEY,
    workspace_id UUID         NOT NULL,
    name         VARCHAR(120) NOT NULL,
    goal         TEXT,
    start_date   DATE         NOT NULL,
    end_date     DATE         NOT NULL,
    status       VARCHAR(16)  NOT NULL DEFAULT 'active',
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_learning_cycles_workspace_id_id
        UNIQUE (workspace_id, id),
    CONSTRAINT fk_learning_cycles_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT ck_learning_cycles_status
        CHECK (status IN ('upcoming', 'active', 'completed')),
    CONSTRAINT ck_learning_cycles_date_range
        CHECK (start_date <= end_date)
);

CREATE INDEX idx_learning_cycles_workspace_dates
    ON learning_cycles (workspace_id, status, start_date DESC);

-- 2. Cycle-to-Task attachments (never mutates tasks.node_id or graph stats)
CREATE TABLE cycle_tasks (
    workspace_id UUID        NOT NULL,
    cycle_id     UUID        NOT NULL,
    task_id      UUID        NOT NULL,
    added_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cycle_tasks_pk
        PRIMARY KEY (workspace_id, cycle_id, task_id),
    CONSTRAINT fk_cycle_tasks_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_cycle_tasks_cycle_same_workspace
        FOREIGN KEY (workspace_id, cycle_id) REFERENCES learning_cycles (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_cycle_tasks_task_same_workspace
        FOREIGN KEY (workspace_id, task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_cycle_tasks_workspace_task
    ON cycle_tasks (workspace_id, task_id);

-- 3. Learning Milestones (explicit human confirmation required; never auto-completed by tasks)
CREATE TABLE learning_milestones (
    id           UUID         PRIMARY KEY,
    workspace_id UUID         NOT NULL,
    name         VARCHAR(120) NOT NULL,
    description  TEXT,
    target_date  DATE,
    completed_at TIMESTAMPTZ,
    sort         INTEGER      NOT NULL DEFAULT 0,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_learning_milestones_workspace_id_id
        UNIQUE (workspace_id, id),
    CONSTRAINT fk_learning_milestones_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE
);

CREATE INDEX idx_learning_milestones_workspace_sort
    ON learning_milestones (workspace_id, sort, target_date);

-- 4. Milestone-to-Task attachments (never mutates tasks.node_id or graph stats)
CREATE TABLE milestone_tasks (
    workspace_id UUID        NOT NULL,
    milestone_id UUID        NOT NULL,
    task_id      UUID        NOT NULL,
    added_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_milestone_tasks_pk
        PRIMARY KEY (workspace_id, milestone_id, task_id),
    CONSTRAINT fk_milestone_tasks_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_milestone_tasks_milestone_same_workspace
        FOREIGN KEY (workspace_id, milestone_id) REFERENCES learning_milestones (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_milestone_tasks_task_same_workspace
        FOREIGN KEY (workspace_id, task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_milestone_tasks_workspace_task
    ON milestone_tasks (workspace_id, task_id);

-- 5. Independent Learning Review & Feynman records (never resets task done status)
CREATE TABLE review_records (
    id               UUID        PRIMARY KEY,
    workspace_id     UUID        NOT NULL,
    node_id          UUID,
    task_id          UUID,
    outcome          VARCHAR(24) NOT NULL DEFAULT 'solid',
    note             TEXT,
    next_review_date DATE,
    reviewed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_review_records_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_records_node_same_workspace
        FOREIGN KEY (workspace_id, node_id) REFERENCES knowledge_nodes (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_review_records_task_same_workspace
        FOREIGN KEY (workspace_id, task_id) REFERENCES tasks (workspace_id, id) ON DELETE CASCADE,
    CONSTRAINT ck_review_records_target
        CHECK ((node_id IS NOT NULL AND task_id IS NULL) OR (node_id IS NULL AND task_id IS NOT NULL)),
    CONSTRAINT ck_review_records_outcome
        CHECK (outcome IN ('solid', 'fuzzy', 'revisit'))
);

CREATE INDEX idx_review_records_workspace_next_date
    ON review_records (workspace_id, next_review_date, reviewed_at DESC)
    WHERE next_review_date IS NOT NULL;

CREATE INDEX idx_review_records_workspace_node
    ON review_records (workspace_id, node_id, reviewed_at DESC)
    WHERE node_id IS NOT NULL;

CREATE INDEX idx_review_records_workspace_task
    ON review_records (workspace_id, task_id, reviewed_at DESC)
    WHERE task_id IS NOT NULL;
