package com.learningos.db;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class SchemaMigrationAndConstraintsIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UuidV7IdentifierGenerator idGenerator;

    private final AtomicLong taskNumberSeq = new AtomicLong(1);

    @Test
    void flywayAppliesAllMigrationsCleanlyOnEmptyDatabase() {
        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied).hasSize(9);
        assertThat(applied[0].getVersion().getVersion()).isEqualTo("001");
        assertThat(applied[0].getState().isApplied()).isTrue();
        assertThat(applied[1].getVersion().getVersion()).isEqualTo("002");
        assertThat(applied[1].getState().isApplied()).isTrue();
        assertThat(applied[2].getVersion().getVersion()).isEqualTo("003");
        assertThat(applied[2].getState().isApplied()).isTrue();
        assertThat(applied[3].getVersion().getVersion()).isEqualTo("004");
        assertThat(applied[3].getState().isApplied()).isTrue();
        assertThat(applied[4].getVersion().getVersion()).isEqualTo("005");
        assertThat(applied[4].getState().isApplied()).isTrue();
        assertThat(applied[5].getVersion().getVersion()).isEqualTo("006");
        assertThat(applied[5].getState().isApplied()).isTrue();
        assertThat(applied[6].getVersion().getVersion()).isEqualTo("007");
        assertThat(applied[6].getState().isApplied()).isTrue();
        assertThat(applied[7].getVersion().getVersion()).isEqualTo("008");
        assertThat(applied[7].getState().isApplied()).isTrue();

        assertThat(applied[8].getVersion().getVersion()).isEqualTo("009");
        assertThat(applied[8].getState().isApplied()).isTrue();

        List<String> tables = jdbcTemplate.queryForList(
                """
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                """,
                String.class
        );
        assertThat(tables).contains(
                "users",
                "workspaces",
                "knowledge_nodes",
                "workflow_statuses",
                "tasks",
                "knowledge_links",
                "task_knowledge_links",
                "activity_logs",
                "ai_connections",
                "ai_connection_workspaces",
                "task_dependencies",
                "external_resources",
                "saved_views",
                "task_templates",
                "learning_cycles",
                "cycle_tasks",
                "learning_milestones",
                "milestone_tasks",
                "review_records",
                "workspace_integrations",
                "auth_refresh_sessions",
                "user_invites",
                "teams",
                "team_members",
                "workspace_groups",
                "flyway_schema_history"
        );
    }

    @Test
    void v007ScopedWorkflowsTemplatesAndIntegrationsConstraintsHold() {
        UUID userId = insertUser();
        UUID wsA = insertWorkspace(userId, "WS V007 A");
        UUID wsB = insertWorkspace(userId, "WS V007 B");
        UUID nodeA = insertNode(wsA, null, "Node A");
        UUID nodeB = insertNode(wsB, null, "Node B");

        // Workspace default status + independent scoped default status on nodeA both allowed
        insertStatus(wsA, "WS Default", "backlog", true);
        UUID scopedDefaultId = idGenerator.generateUuid();
        jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, scope_node_id, name, color, category, sort, is_default)
                VALUES (?, ?, ?, 'Node Default', '#3b82f6', 'backlog', 0, true)
                """,
                scopedDefaultId, wsA, nodeA
        );

        // Second default status on same scope_node_id rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, scope_node_id, name, color, category, sort, is_default)
                VALUES (?, ?, ?, 'Node Default 2', '#3b82f6', 'todo', 1, true)
                """,
                idGenerator.generateUuid(), wsA, nodeA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_workflow_statuses_scope_node_default");

        // Cross-workspace scope_node_id rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, scope_node_id, name, color, category, sort, is_default)
                VALUES (?, ?, ?, 'Cross WS Scoped', '#3b82f6', 'todo', 1, false)
                """,
                idGenerator.generateUuid(), wsA, nodeB
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_workflow_statuses_scope_node_same_workspace");

        // Cross-workspace task_templates.node_id rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO task_templates (id, workspace_id, node_id, name, default_priority, subtask_titles, sort)
                VALUES (?, ?, ?, 'Cross WS Tpl', 'none', '[]'::jsonb, 0)
                """,
                idGenerator.generateUuid(), wsA, nodeB
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_task_templates_node_same_workspace");

        // workspace_integrations provider & uniqueness constraints
        UUID intId = idGenerator.generateUuid();
        jdbcTemplate.update(
                """
                INSERT INTO workspace_integrations (id, workspace_id, provider, auth_mode, encrypted_credentials, masked_hint)
                VALUES (?, ?, 'notion', 'internal_token', 'enc-val', 'ntn_****1234')
                """,
                intId, wsA
        );
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO workspace_integrations (id, workspace_id, provider, auth_mode, encrypted_credentials, masked_hint)
                VALUES (?, ?, 'notion', 'internal_token', 'enc-val-2', 'ntn_****5678')
                """,
                idGenerator.generateUuid(), wsA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_workspace_integrations_workspace_provider");

        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO workspace_integrations (id, workspace_id, provider, auth_mode, encrypted_credentials, masked_hint)
                VALUES (?, ?, 'linear', 'internal_token', 'enc-val', 'lin_****1234')
                """,
                idGenerator.generateUuid(), wsB
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_workspace_integrations_provider");
    }

    @Test
    void v008MultiUserAuthSessionsAndInvitesConstraintsHold() {
        UUID userA = idGenerator.generateUuid();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name, system_role, status, token_version) VALUES (?, ?, ?, 'admin', 'active', 0)",
                userA, "CaseCheck@LearningOS.Local", "Case Check"
        );

        // Case-insensitive unique email index
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (?, ?, ?)",
                idGenerator.generateUuid(), "casecheck@learningos.local", "Dup Email"
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_users_email_lower");

        // Invalid system_role rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name, system_role) VALUES (?, ?, ?, 'superadmin')",
                idGenerator.generateUuid(), "badrole@learningos.local", "Bad Role"
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_users_system_role");

        // Invalid status rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name, status) VALUES (?, ?, ?, 'banned')",
                idGenerator.generateUuid(), "badstatus@learningos.local", "Bad Status"
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_users_status");

        // Duplicate refresh token SHA-256 rejected
        UUID familyId = idGenerator.generateUuid();
        String hash = "a".repeat(64);
        jdbcTemplate.update(
                """
                INSERT INTO auth_refresh_sessions (id, user_id, token_family_id, token_sha256, expires_at)
                VALUES (?, ?, ?, ?, NOW() + INTERVAL '30 days')
                """,
                idGenerator.generateUuid(), userA, familyId, hash
        );
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO auth_refresh_sessions (id, user_id, token_family_id, token_sha256, expires_at)
                VALUES (?, ?, ?, ?, NOW() + INTERVAL '30 days')
                """,
                idGenerator.generateUuid(), userA, familyId, hash
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_auth_refresh_sessions_token_sha256");

        // Invite code uniqueness and used_count <= max_uses check
        jdbcTemplate.update(
                "INSERT INTO user_invites (id, code, created_by, max_uses, used_count) VALUES (?, 'LOS-TEST-0001-0001', ?, 1, 0)",
                idGenerator.generateUuid(), userA
        );
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO user_invites (id, code, created_by, max_uses, used_count) VALUES (?, 'LOS-TEST-0001-0001', ?, 1, 0)",
                idGenerator.generateUuid(), userA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_user_invites_code");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO user_invites (id, code, created_by, max_uses, used_count) VALUES (?, 'LOS-TEST-0002-0002', ?, 1, 2)",
                idGenerator.generateUuid(), userA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_user_invites_used_count");
    }

    @Test
    void v003ConstraintsRejectCrossWorkspaceLinksSelfLinkAndInvalidActorType() {
        UUID userId = insertUser();
        UUID wsA = insertWorkspace(userId, "WS V003 A");
        UUID wsB = insertWorkspace(userId, "WS V003 B");
        UUID statusA = insertStatus(wsA, "Todo A", "todo");
        UUID nodeA = insertNode(wsA, null, "Node A");
        UUID nodeB = insertNode(wsB, null, "Node B");
        UUID taskA = insertTask(wsA, nodeA, null, statusA, "Task A");

        // Self-link rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO knowledge_links (id, workspace_id, source_node_id, target_node_id) VALUES (?, ?, ?, ?)",
                idGenerator.generateUuid(), wsA, nodeA, nodeA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_knowledge_links_no_self_link");

        // Cross-workspace knowledge link rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO knowledge_links (id, workspace_id, source_node_id, target_node_id) VALUES (?, ?, ?, ?)",
                idGenerator.generateUuid(), wsA, nodeA, nodeB
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_knowledge_links_target_same_workspace");

        // Cross-workspace task_knowledge_links rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO task_knowledge_links (workspace_id, task_id, node_id) VALUES (?, ?, ?)",
                wsA, taskA, nodeB
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_task_knowledge_links_node_same_workspace");

        // Invalid activity_logs.actor_type rejected
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO activity_logs (id, workspace_id, actor_user_id, actor_type, source, action, entity_type, entity_id)
                VALUES (?, ?, ?, 'bot', 'rest', 'test.action', 'task', ?)
                """,
                idGenerator.generateUuid(), wsA, userId, taskA
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_activity_logs_actor_type");
    }

    @Test
    void partialUniqueIndexAllowsAtMostOneDefaultWorkflowStatusPerWorkspace() {
        UUID userId = insertUser();
        UUID wsA = insertWorkspace(userId, "WS Default Status A");
        UUID wsB = insertWorkspace(userId, "WS Default Status B");

        // Workspace A: one default status + multiple non-default statuses are allowed
        insertStatus(wsA, "Backlog", "backlog", true);
        insertStatus(wsA, "Todo", "todo", false);
        insertStatus(wsA, "Done", "done", false);

        // Workspace B: independent default status is allowed
        insertStatus(wsB, "Backlog", "backlog", true);

        // Workspace A: a second default status must be rejected by uq_workflow_statuses_workspace_default
        assertThatThrownBy(() -> insertStatus(wsA, "Second Default", "todo", true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_workflow_statuses_workspace_default");
    }

    @Test
    void checkConstraintRejectsInvalidWorkflowStatusCategory() {
        UUID userId = insertUser();
        UUID workspaceId = insertWorkspace(userId, "WS Invalid Category");

        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, name, color, category, sort)
                VALUES (?, ?, 'Invalid', '#000000', 'invalid_category', 0)
                """,
                idGenerator.generateUuid(), workspaceId
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_workflow_statuses_category");
    }

    @Test
    void checkConstraintRejectsInboxTaskWithParentTask() {
        UUID userId = insertUser();
        UUID workspaceId = insertWorkspace(userId, "WS Inbox Check");
        UUID statusId = insertStatus(workspaceId, "Backlog", "backlog");
        UUID nodeId = insertNode(workspaceId, null, "Root Node");
        UUID parentTaskId = insertTask(workspaceId, nodeId, null, statusId, "Parent Task");

        // Inbox task (node_id IS NULL) with parent_task_id IS NULL is allowed
        UUID validInboxTaskId = insertTask(workspaceId, null, null, statusId, "Valid Inbox Task");
        assertThat(validInboxTaskId).isNotNull();

        // Inbox task (node_id IS NULL) with parent_task_id IS NOT NULL must be rejected
        assertThatThrownBy(() -> insertTask(workspaceId, null, parentTaskId, statusId, "Invalid Inbox Subtask"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tasks_inbox_no_parent");
    }

    @Test
    void checkConstraintRejectsSelfReferencingNodeAndTask() {
        UUID userId = insertUser();
        UUID workspaceId = insertWorkspace(userId, "WS Self Ref");
        UUID statusId = insertStatus(workspaceId, "Todo", "todo");

        UUID selfNodeId = idGenerator.generateUuid();
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO knowledge_nodes (id, workspace_id, parent_id, name, sort)
                VALUES (?, ?, ?, 'Self Node', 0)
                """,
                selfNodeId, workspaceId, selfNodeId
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_knowledge_nodes_no_self_parent");

        UUID nodeId = insertNode(workspaceId, null, "Valid Node");
        UUID selfTaskId = idGenerator.generateUuid();
        assertThatThrownBy(() -> jdbcTemplate.update(
                """
                INSERT INTO tasks (id, workspace_id, node_id, parent_task_id, task_number, title, status_id)
                VALUES (?, ?, ?, ?, ?, 'Self Task', ?)
                """,
                selfTaskId, workspaceId, nodeId, selfTaskId, taskNumberSeq.getAndIncrement(), statusId
        )).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_tasks_no_self_parent");
    }

    @Test
    void compositeForeignKeysRejectCrossWorkspaceReferences() {
        UUID userId = insertUser();
        UUID wsA = insertWorkspace(userId, "Workspace A");
        UUID wsB = insertWorkspace(userId, "Workspace B");

        UUID statusA = insertStatus(wsA, "Todo A", "todo");
        UUID statusB = insertStatus(wsB, "Todo B", "todo");
        UUID nodeA = insertNode(wsA, null, "Node A");
        UUID nodeB = insertNode(wsB, null, "Node B");
        UUID taskA = insertTask(wsA, nodeA, null, statusA, "Task A");

        // 1. Cross-workspace knowledge_nodes parent_id rejected
        assertThatThrownBy(() -> insertNode(wsB, nodeA, "Cross-WS Child Node"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_knowledge_nodes_parent_same_workspace");

        // 2. Cross-workspace task -> node rejected
        assertThatThrownBy(() -> insertTask(wsB, nodeA, null, statusB, "Cross-WS Task Node"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_tasks_node_same_workspace");

        // 3. Cross-workspace task -> status rejected
        assertThatThrownBy(() -> insertTask(wsB, nodeB, null, statusA, "Cross-WS Task Status"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_tasks_status_same_workspace");

        // 4. Cross-workspace task -> parent_task rejected
        assertThatThrownBy(() -> insertTask(wsB, nodeB, taskA, statusB, "Cross-WS Subtask"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_tasks_parent_same_workspace");
    }

    private UUID insertUser() {
        UUID id = idGenerator.generateUuid();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (?, ?, ?)",
                id, "user-" + id + "@learningos.local", "Test User"
        );
        return id;
    }

    private UUID insertWorkspace(UUID ownerUserId, String name) {
        UUID id = idGenerator.generateUuid();
        jdbcTemplate.update(
                "INSERT INTO workspaces (id, owner_user_id, name) VALUES (?, ?, ?)",
                id, ownerUserId, name
        );
        return id;
    }

    private UUID insertStatus(UUID workspaceId, String name, String category) {
        return insertStatus(workspaceId, name, category, false);
    }

    private UUID insertStatus(UUID workspaceId, String name, String category, boolean isDefault) {
        UUID id = idGenerator.generateUuid();
        jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, name, color, category, sort, is_default)
                VALUES (?, ?, ?, '#64748b', ?, 0, ?)
                """,
                id, workspaceId, name, category, isDefault
        );
        return id;
    }

    private UUID insertNode(UUID workspaceId, UUID parentId, String name) {
        UUID id = idGenerator.generateUuid();
        jdbcTemplate.update(
                """
                INSERT INTO knowledge_nodes (id, workspace_id, parent_id, name, sort)
                VALUES (?, ?, ?, ?, 0)
                """,
                id, workspaceId, parentId, name
        );
        return id;
    }

    private UUID insertTask(UUID workspaceId, UUID nodeId, UUID parentTaskId, UUID statusId, String title) {
        UUID id = idGenerator.generateUuid();
        jdbcTemplate.update(
                """
                INSERT INTO tasks (id, workspace_id, node_id, parent_task_id, task_number, title, status_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id, workspaceId, nodeId, parentTaskId, taskNumberSeq.getAndIncrement(), title, statusId
        );
        return id;
    }
}
