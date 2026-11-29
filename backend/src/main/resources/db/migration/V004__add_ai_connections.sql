-- V004: Independent AI Connections with per-connection workspace scopes and permissions (DEC-017, DEC-027)
-- Naming conventions: snake_case tables/columns; idx_, uq_, fk_, ck_ constraints.
-- No hardcoded database roles; Supabase default privileges handle runtime grants.

CREATE TABLE ai_connections (
    id            UUID         PRIMARY KEY,
    owner_user_id UUID         NOT NULL,
    name          VARCHAR(120) NOT NULL,
    provider      VARCHAR(64)  NOT NULL,
    token_prefix  VARCHAR(24)  NOT NULL,
    token_sha256  VARCHAR(64)  NOT NULL,
    permissions   JSONB        NOT NULL DEFAULT '[]'::jsonb,
    last_used_at  TIMESTAMPTZ,
    expires_at    TIMESTAMPTZ,
    revoked_at    TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_ai_connections_owner_user FOREIGN KEY (owner_user_id) REFERENCES users (id),
    CONSTRAINT uq_ai_connections_token_sha256 UNIQUE (token_sha256)
);

CREATE INDEX idx_ai_connections_owner_user_id
    ON ai_connections (owner_user_id, created_at DESC);

CREATE TABLE ai_connection_workspaces (
    connection_id UUID NOT NULL,
    workspace_id  UUID NOT NULL,
    CONSTRAINT uq_ai_connection_workspaces_pk PRIMARY KEY (connection_id, workspace_id),
    CONSTRAINT fk_ai_connection_workspaces_connection
        FOREIGN KEY (connection_id) REFERENCES ai_connections (id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_connection_workspaces_workspace
        FOREIGN KEY (workspace_id) REFERENCES workspaces (id) ON DELETE CASCADE
);

CREATE INDEX idx_ai_connection_workspaces_workspace_id
    ON ai_connection_workspaces (workspace_id);

-- Link AI activity logs to the specific AI Connection for precise auditability.
ALTER TABLE activity_logs
    ADD COLUMN ai_connection_id UUID,
    ADD CONSTRAINT fk_activity_logs_ai_connection FOREIGN KEY (ai_connection_id) REFERENCES ai_connections (id);

CREATE INDEX idx_activity_logs_ai_connection_id
    ON activity_logs (ai_connection_id)
    WHERE ai_connection_id IS NOT NULL;
