package com.learningos.workspace.mapper;

import com.learningos.common.id.UuidV7IdentifierGenerator;
import com.learningos.workspace.vo.TeamResponse;
import com.learningos.workspace.vo.WorkspaceGroupResponse;
import com.learningos.workspace.vo.WorkspaceMemberResponse;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CollaborationRepository {
    private static final String WORKSPACE_ACCESS = """
            SELECT w.*, t.name AS team_name, g.name AS group_name,
                   CASE WHEN w.team_id IS NULL THEN 'owner' ELSE m.role END AS my_role
            FROM workspaces w
            LEFT JOIN teams t ON t.id = w.team_id
            LEFT JOIN workspace_groups g ON g.id = w.group_id
            LEFT JOIN team_members m ON m.team_id = w.team_id AND m.user_id = :user
            JOIN users u ON u.id = :user AND u.status = 'active'
            WHERE w.deleted_at IS NULL
              AND ((w.team_id IS NULL AND w.owner_user_id = :user) OR m.user_id IS NOT NULL)
            """;
    private static final String TEAM_LIST = """
            SELECT t.id, t.name, t.slug, t.description, t.icon, m.role AS my_role,
                   (SELECT count(*) FROM team_members tm JOIN users u ON u.id = tm.user_id
                    WHERE tm.team_id = t.id AND u.status = 'active') AS member_count,
                   (SELECT count(*) FROM workspaces w WHERE w.team_id = t.id AND w.deleted_at IS NULL) AS workspace_count
            FROM teams t JOIN team_members m ON m.team_id = t.id
            JOIN users u ON u.id = m.user_id AND u.status = 'active'
            WHERE m.user_id = :user
            """;
    private static final String TEAM_MEMBERS = """
            SELECT u.id AS user_id, u.email, COALESCE(u.display_name, u.email) AS display_name, m.role, m.created_at
            FROM team_members m JOIN users u ON u.id = m.user_id
            WHERE m.team_id = :team AND u.status = 'active'
            """;
    private final JdbcClient jdbc;
    private final UuidV7IdentifierGenerator ids;

    public CollaborationRepository(JdbcClient jdbc, UuidV7IdentifierGenerator ids) {
        this.jdbc = jdbc;
        this.ids = ids;
    }

    public List<WorkspaceResponse> workspaces(UUID user) {
        return jdbc.sql(WORKSPACE_ACCESS + " ORDER BY w.created_at, w.id")
                .param("user", user).query(CollaborationRepository::workspace).list();
    }

    public Optional<WorkspaceResponse> workspace(UUID workspace, UUID user) {
        return jdbc.sql(WORKSPACE_ACCESS + " AND w.id = :workspace")
                .param("user", user).param("workspace", workspace)
                .query(CollaborationRepository::workspace).optional();
    }

    private static WorkspaceResponse workspace(ResultSet rs, int row) throws SQLException {
        return new WorkspaceResponse(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("icon"), rs.getString("issue_prefix"), rs.getLong("version"),
                instant(rs, "created_at"), instant(rs, "updated_at"), rs.getObject("team_id", UUID.class),
                rs.getString("team_name"), rs.getObject("group_id", UUID.class), rs.getString("group_name"),
                rs.getString("my_role"));
    }

    public List<UUID> activeTeamWorkspaceIds(UUID team) {
        return jdbc.sql("SELECT id FROM workspaces WHERE team_id = :team AND deleted_at IS NULL")
                .param("team", team).query(UUID.class).list();
    }

    public List<TeamResponse> teams(UUID user) {
        return jdbc.sql(TEAM_LIST + " ORDER BY t.name, t.id").param("user", user).query(TeamResponse.class).list();
    }

    public TeamResponse team(UUID team, UUID user) {
        return jdbc.sql(TEAM_LIST + " AND t.id = :team").param("user", user).param("team", team)
                .query(TeamResponse.class).single();
    }

    public Optional<String> teamRole(UUID team, UUID user) {
        return jdbc.sql("""
                SELECT m.role FROM team_members m JOIN users u ON u.id = m.user_id
                WHERE m.team_id = :team AND m.user_id = :user AND u.status = 'active'
                """).param("team", team).param("user", user).query(String.class).optional();
    }

    public void lockWorkspace(UUID workspace) {
        jdbc.sql("SELECT id FROM workspaces WHERE id = :workspace FOR NO KEY UPDATE")
                .param("workspace", workspace).query(UUID.class).optional();
    }

    public void lockMembership(UUID team, UUID user) {
        jdbc.sql("SELECT id FROM team_members WHERE team_id = :team AND user_id = :user FOR SHARE")
                .param("team", team).param("user", user).query(UUID.class).optional();
    }

    public boolean lockTeam(UUID team) {
        return jdbc.sql("SELECT id FROM teams WHERE id = :team FOR UPDATE")
                .param("team", team).query(UUID.class).optional().isPresent();
    }

    public void insertTeam(UUID id, String name, String slug, String description, String icon, UUID user) {
        jdbc.sql("""
                INSERT INTO teams (id, name, slug, description, icon, created_by)
                VALUES (:id, :name, :slug, :description, :icon, :user)
                """).param("id", id).param("name", name).param("slug", slug)
                .param("description", description).param("icon", icon).param("user", user).update();
    }

    public void updateTeam(UUID id, String name, String description, String icon) {
        jdbc.sql("""
                UPDATE teams SET name = COALESCE(:name, name), description = COALESCE(:description, description),
                                 icon = COALESCE(:icon, icon), updated_at = NOW()
                WHERE id = :id
                """).param("id", id).param("name", name).param("description", description).param("icon", icon).update();
    }

    public List<WorkspaceMemberResponse> teamMembers(UUID team) {
        return jdbc.sql(TEAM_MEMBERS + " ORDER BY u.display_name, u.email, u.id")
                .param("team", team).query(CollaborationRepository::member).list();
    }

    public Optional<WorkspaceMemberResponse> teamMember(UUID team, UUID user) {
        return jdbc.sql(TEAM_MEMBERS + " AND u.id = :user").param("team", team).param("user", user)
                .query(CollaborationRepository::member).optional();
    }

    public Optional<WorkspaceMemberResponse> personalMember(UUID user) {
        return jdbc.sql("""
                SELECT id AS user_id, email, COALESCE(display_name, email) AS display_name, 'owner' AS role, created_at
                FROM users WHERE id = :user AND status = 'active'
                """).param("user", user).query(CollaborationRepository::member).optional();
    }

    private static WorkspaceMemberResponse member(ResultSet rs, int row) throws SQLException {
        return new WorkspaceMemberResponse(rs.getObject("user_id", UUID.class), rs.getString("email"),
                rs.getString("display_name"), rs.getString("role"), instant(rs, "created_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    public Optional<UUID> activeUserByEmail(String email) {
        return jdbc.sql("SELECT id FROM users WHERE lower(email) = lower(:email) AND status = 'active'")
                .param("email", email).query(UUID.class).optional();
    }

    public boolean insertMember(UUID team, UUID user, String role) {
        return jdbc.sql("""
                INSERT INTO team_members (id, team_id, user_id, role) VALUES (:id, :team, :user, :role)
                ON CONFLICT (team_id, user_id) DO NOTHING
                """).param("id", ids.generateUuid()).param("team", team).param("user", user).param("role", role).update() == 1;
    }

    public long activeOwners(UUID team) {
        return jdbc.sql("""
                SELECT count(*) FROM team_members m JOIN users u ON u.id = m.user_id
                WHERE m.team_id = :team AND m.role = 'owner' AND u.status = 'active'
                """).param("team", team).query(Long.class).single();
    }

    public void updateMember(UUID team, UUID user, String role) {
        jdbc.sql("""
                UPDATE team_members SET role = :role, updated_at = NOW() WHERE team_id = :team AND user_id = :user
                """).param("team", team).param("user", user).param("role", role).update();
    }

    public void removeMember(UUID team, UUID user) {
        jdbc.sql("DELETE FROM team_members WHERE team_id = :team AND user_id = :user")
                .param("team", team).param("user", user).update();
        jdbc.sql("""
                UPDATE tasks SET assignee_user_id = NULL, version = version + 1, updated_at = NOW()
                WHERE assignee_user_id = :user AND workspace_id IN (SELECT id FROM workspaces WHERE team_id = :team)
                """).param("team", team).param("user", user).update();
    }

    public void clearIneligibleAssignees(UUID workspace, UUID team) {
        jdbc.sql("""
                UPDATE tasks SET assignee_user_id = NULL, version = version + 1, updated_at = NOW()
                WHERE workspace_id = :workspace AND assignee_user_id IS NOT NULL AND NOT EXISTS (
                    SELECT 1 FROM team_members m JOIN users u ON u.id = m.user_id
                    WHERE m.team_id = :team AND m.user_id = tasks.assignee_user_id AND u.status = 'active'
                )
                """).param("workspace", workspace).param("team", team).update();
    }

    public List<WorkspaceGroupResponse> groups(UUID user) {
        return jdbc.sql("""
                SELECT g.id, g.owner_user_id, g.team_id, g.name, g.sort
                FROM workspace_groups g
                JOIN users u ON u.id = :user AND u.status = 'active'
                WHERE g.owner_user_id = :user OR EXISTS (
                    SELECT 1 FROM team_members m WHERE m.team_id = g.team_id AND m.user_id = :user
                )
                ORDER BY g.sort, g.name, g.id
                """).param("user", user).query(WorkspaceGroupResponse.class).list();
    }

    public Optional<WorkspaceGroupResponse> group(UUID id) {
        return jdbc.sql("SELECT id, owner_user_id, team_id, name, sort FROM workspace_groups WHERE id = :id")
                .param("id", id).query(WorkspaceGroupResponse.class).optional();
    }

    public void insertGroup(UUID id, UUID user, UUID team, String name, int sort) {
        jdbc.sql("""
                INSERT INTO workspace_groups (id, owner_user_id, team_id, name, sort)
                VALUES (:id, :user, :team, :name, :sort)
                """).param("id", id).param("user", user).param("team", team).param("name", name).param("sort", sort).update();
    }

    public void updateGroup(UUID id, String name, Integer sort) {
        jdbc.sql("""
                UPDATE workspace_groups SET name = COALESCE(:name, name), sort = COALESCE(:sort, sort), updated_at = NOW()
                WHERE id = :id
                """).param("id", id).param("name", name).param("sort", sort).update();
    }

    public void removeGroup(UUID id) {
        jdbc.sql("DELETE FROM workspace_groups WHERE id = :id").param("id", id).update();
    }
}
