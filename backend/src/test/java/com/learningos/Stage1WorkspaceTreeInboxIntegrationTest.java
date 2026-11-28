package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Stage1WorkspaceTreeInboxIntegrationTest extends AbstractPostgresIntegrationTest {

    static final CurrentUser USER_A = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000101"),
            "user-a@learningos.local",
            "User A"
    );
    static final CurrentUser USER_B = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000202"),
            "user-b@learningos.local",
            "User B"
    );

    private static final ThreadLocal<CurrentUser> ACTIVE_USER = ThreadLocal.withInitial(() -> USER_A);

    @TestConfiguration
    static class SwitchableIdentityConfig {

        @Bean
        @Primary
        CurrentUserProvider switchableCurrentUserProvider() {
            return () -> Optional.ofNullable(ACTIVE_USER.get());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WorkflowStatusApi workflowStatusApi;

    @AfterEach
    void resetUser() {
        ACTIVE_USER.set(USER_A);
    }

    @Test
    void workspaceSeedingAndInboxQuickCaptureWorkEndToEnd() throws Exception {
        ACTIVE_USER.set(USER_A);

        // 1. Create workspace (idempotently inserts user A and seeds 6 statuses)
        MvcResult wsResult = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"CS Foundations\",\"icon\":\"book\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("CS Foundations"))
                .andExpect(jsonPath("$.icon").value("book"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();

        UUID workspaceId = UUID.fromString(objectMapper.readTree(wsResult.getResponse().getContentAsString()).get("id").asText());

        // Verify 6 default statuses exist and ONLY backlog is default
        List<WorkflowStatusView> statuses = workflowStatusApi.listByWorkspaceId(workspaceId);
        assertThat(statuses).hasSize(6);
        assertThat(statuses).extracting(WorkflowStatusView::category)
                .containsExactly("backlog", "todo", "in_progress", "review", "done", "canceled");
        List<WorkflowStatusView> defaults = statuses.stream().filter(WorkflowStatusView::isDefault).toList();
        assertThat(defaults).hasSize(1);
        assertThat(defaults.get(0).category()).isEqualTo("backlog");
        UUID defaultBacklogStatusId = defaults.get(0).id();

        // 2. Capture Inbox task with only title
        MvcResult inboxCreateResult = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/inbox", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Read DDIA Chapter 7\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.workspaceId").value(workspaceId.toString()))
                .andExpect(jsonPath("$.nodeId").doesNotExist())
                .andExpect(jsonPath("$.parentTaskId").doesNotExist())
                .andExpect(jsonPath("$.title").value("Read DDIA Chapter 7"))
                .andExpect(jsonPath("$.statusId").value(defaultBacklogStatusId.toString()))
                .andReturn();

        String createdTaskId = objectMapper.readTree(inboxCreateResult.getResponse().getContentAsString()).get("id").asText();

        // 3. List Inbox returns the captured task
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/inbox", workspaceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(createdTaskId))
                .andExpect(jsonPath("$[0].title").value("Read DDIA Chapter 7"));
    }

    @Test
    void tenantIsolationAndOptimisticLockingEnforce404And409Semantics() throws Exception {
        ACTIVE_USER.set(USER_A);

        // User A creates two workspaces
        UUID wsA1 = createWorkspace("User A WS1");
        UUID wsA2 = createWorkspace("User A WS2");

        // User A creates a node in wsA1
        UUID nodeA1 = createNode(wsA1, null, "Operating Systems", 0);

        // Cross-workspace parentId in same user's other workspace must be rejected (404)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", wsA2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":\"" + nodeA1 + "\",\"name\":\"Cross-WS Child\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // Optimistic locking on workspace update: version 0 -> 1 succeeds; stale version 0 -> 409
        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"User A WS1 Renamed\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("User A WS1 Renamed"))
                .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Stale Update\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Optimistic locking on node update: version 0 -> 1 succeeds; stale version 0 -> 409
        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}", wsA1, nodeA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"OS Kernel\",\"sort\":5,\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("OS Kernel"))
                .andExpect(jsonPath("$.sort").value(5))
                .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}", wsA1, nodeA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Stale Node\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Switch to User B: all access/mutations on User A's workspace, nodes, and inbox must return 404 (not 409)
        ACTIVE_USER.set(USER_B);

        mockMvc.perform(get("/api/v1/workspaces"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + wsA1 + "')]").isEmpty());

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijack\",\"version\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijack Wrong Version\",\"version\":999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", wsA1))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized Node\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}", wsA1, nodeA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijack Node\",\"version\":1}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/move", wsA1, nodeA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":null,\"version\":1}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/inbox", wsA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Unauthorized Inbox\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/inbox", wsA1))
                .andExpect(status().isNotFound());
    }

    @Test
    void treeQueryAndMoveToRootWorkAsExpected() throws Exception {
        ACTIVE_USER.set(USER_A);

        UUID ws = createWorkspace("Tree Ordering WS");
        UUID rootB = createNode(ws, null, "Root B", 20);
        UUID rootA = createNode(ws, null, "Root A", 10);
        UUID childA1 = createNode(ws, rootA, "Child A1", 1);

        // Tree returns roots sorted by sort ASC, with nested children
        MvcResult treeRes = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode tree = objectMapper.readTree(treeRes.getResponse().getContentAsString());
        assertThat(tree).hasSize(2);
        assertThat(tree.get(0).get("id").asText()).isEqualTo(rootA.toString());
        assertThat(tree.get(0).get("children")).hasSize(1);
        assertThat(tree.get(0).get("children").get(0).get("id").asText()).isEqualTo(childA1.toString());
        assertThat(tree.get(1).get("id").asText()).isEqualTo(rootB.toString());

        // Move childA1 to top-level (parentId = null)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/move", ws, childA1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":null,\"sort\":5,\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.sort").value(5))
                .andExpect(jsonPath("$.version").value(1));

        MvcResult afterMoveRes = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode afterTree = objectMapper.readTree(afterMoveRes.getResponse().getContentAsString());
        assertThat(afterTree).hasSize(3);
        assertThat(afterTree.get(0).get("id").asText()).isEqualTo(childA1.toString());
    }

    private UUID createWorkspace(String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID workspaceId, UUID parentId, String name, int sort) throws Exception {
        String parentJson = parentId == null ? "null" : "\"" + parentId + "\"";
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":" + parentJson + ",\"name\":\"" + name + "\",\"sort\":" + sort + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }
}
