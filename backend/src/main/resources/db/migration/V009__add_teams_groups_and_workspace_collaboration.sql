CREATE TABLE public.teams (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    slug VARCHAR(64) NOT NULL,
    description TEXT,
    icon VARCHAR(64),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_teams_slug UNIQUE (slug),
    CONSTRAINT fk_teams_created_by FOREIGN KEY (created_by) REFERENCES public.users(id)
);
CREATE UNIQUE INDEX uq_teams_slug_lower ON public.teams (LOWER(slug));

CREATE TABLE public.team_members (
    id UUID PRIMARY KEY,
    team_id UUID NOT NULL,
    user_id UUID NOT NULL,
    role VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_team_members_pair UNIQUE (team_id, user_id),
    CONSTRAINT fk_team_members_team FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE,
    CONSTRAINT fk_team_members_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE,
    CONSTRAINT ck_team_members_role CHECK (role IN ('owner', 'admin', 'member', 'viewer'))
);
CREATE INDEX idx_team_members_user ON public.team_members (user_id);

CREATE TABLE public.workspace_groups (
    id UUID PRIMARY KEY,
    owner_user_id UUID,
    team_id UUID,
    name VARCHAR(100) NOT NULL,
    sort INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_workspace_groups_owner FOREIGN KEY (owner_user_id) REFERENCES public.users(id) ON DELETE CASCADE,
    CONSTRAINT fk_workspace_groups_team FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE CASCADE,
    CONSTRAINT ck_workspace_groups_scope CHECK ((owner_user_id IS NOT NULL) <> (team_id IS NOT NULL))
);
CREATE INDEX idx_workspace_groups_owner ON public.workspace_groups (owner_user_id);
CREATE INDEX idx_workspace_groups_team ON public.workspace_groups (team_id);

ALTER TABLE public.workspaces
    ADD COLUMN team_id UUID,
    ADD COLUMN group_id UUID,
    ADD CONSTRAINT fk_workspaces_team FOREIGN KEY (team_id) REFERENCES public.teams(id) ON DELETE SET NULL,
    ADD CONSTRAINT fk_workspaces_group FOREIGN KEY (group_id) REFERENCES public.workspace_groups(id) ON DELETE SET NULL;
CREATE INDEX idx_workspaces_team ON public.workspaces (team_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_workspaces_group ON public.workspaces (group_id) WHERE deleted_at IS NULL;

ALTER TABLE public.tasks
    ADD COLUMN assignee_user_id UUID,
    ADD CONSTRAINT fk_tasks_assignee_user FOREIGN KEY (assignee_user_id) REFERENCES public.users(id) ON DELETE SET NULL;
CREATE INDEX idx_tasks_workspace_assignee ON public.tasks (workspace_id, assignee_user_id) WHERE deleted_at IS NULL;

ALTER TABLE public.review_records
    ADD COLUMN reviewer_user_id UUID,
    ADD CONSTRAINT fk_review_records_reviewer FOREIGN KEY (reviewer_user_id) REFERENCES public.users(id) ON DELETE SET NULL;
