-- V008: Multi-user JWT authentication, revocable refresh sessions, and invite-only registration

ALTER TABLE users
    ADD COLUMN password_hash       VARCHAR(255),
    ADD COLUMN system_role         VARCHAR(16)  NOT NULL DEFAULT 'user',
    ADD COLUMN status              VARCHAR(16)  NOT NULL DEFAULT 'active',
    ADD COLUMN token_version       BIGINT       NOT NULL DEFAULT 0,
    ADD COLUMN last_login_at       TIMESTAMPTZ,
    ADD COLUMN password_changed_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_users_system_role CHECK (system_role IN ('admin', 'user')),
    ADD CONSTRAINT ck_users_status CHECK (status IN ('active', 'disabled')),
    ADD CONSTRAINT ck_users_token_version CHECK (token_version >= 0);

CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));

CREATE TABLE auth_refresh_sessions (
    id                 UUID         PRIMARY KEY,
    user_id            UUID         NOT NULL,
    token_family_id    UUID         NOT NULL,
    token_sha256       VARCHAR(64)  NOT NULL,
    device_label       VARCHAR(160),
    user_agent         VARCHAR(512),
    ip_summary         VARCHAR(64),
    last_active_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    expires_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    revoked_at         TIMESTAMPTZ,
    replaced_by_id     UUID,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_auth_refresh_sessions_token_sha256 UNIQUE (token_sha256),
    CONSTRAINT fk_auth_refresh_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_auth_refresh_sessions_user_active
    ON auth_refresh_sessions (user_id, last_active_at DESC)
    WHERE revoked_at IS NULL;

CREATE INDEX idx_auth_refresh_sessions_family
    ON auth_refresh_sessions (token_family_id);

CREATE TABLE user_invites (
    id              UUID         PRIMARY KEY,
    code            VARCHAR(40)  NOT NULL,
    created_by      UUID         NOT NULL,
    note            VARCHAR(200),
    max_uses        INTEGER      NOT NULL DEFAULT 1,
    used_count      INTEGER      NOT NULL DEFAULT 0,
    expires_at      TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_invites_code UNIQUE (code),
    CONSTRAINT fk_user_invites_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_invites_max_uses CHECK (max_uses >= 1 AND max_uses <= 1000),
    CONSTRAINT ck_user_invites_used_count CHECK (used_count >= 0 AND used_count <= max_uses)
);

CREATE INDEX idx_user_invites_created_by ON user_invites (created_by, created_at DESC);
