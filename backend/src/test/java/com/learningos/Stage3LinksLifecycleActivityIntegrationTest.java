package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Stage3LinksLifecycleActivityIntegrationTest extends AbstractPostgresIntegrationTest {

    static final CurrentUser USER_A = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000401"),
            "stage3-a@learningos.local",
            "Stage3 User A"
    );
    static final CurrentUser USER_B = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000402"),
            "stage3-b@learningos.local",
            "Stage3 User B"
    );

    private static final ThreadLocal<CurrentUser> ACTIVE_USER = ThreadLocal.withInitial(() -> USER_A);

    @TestConfiguration
    static class SwitchableIdentityConfig {
        @Bean
        @Primary
        CurrentUserProvider stage3SwitchableCurrentUserProvider() {
            return () -> Optional.ofNullable(ACTIVE_USER.get());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ActivityLogApi activityLogApi;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void resetUser() {
        ACTIVE_USER.set(USER_A);
    }

    @Test
    void knowledgeLinksAndTaskSecondaryLinksRespectIsolationAndDoNotAffectGraphStats() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws1 = createWorkspace("Links WS 1");
        UUID ws2 = createWorkspace("Links WS 2");

        UUID nodeA = createNode(ws1, null, "OS");
        UUID nodeB = createNode(ws1, null, "Networks");
        UUID nodeOtherWs = createNode(ws2, null, "Other WS Node");

        UUID taskInA = createTask(ws1, nodeA, "Study TCP vs IPC", null);

        // Cross-workspace knowledge link rejected (404)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/links", ws1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceNodeId\":\"" + nodeA + "\",\"targetNodeId\":\"" + nodeOtherWs + "\"}"))
                .andExpect(status().isNotFound());

        // Create valid intra-workspace knowledge link A -> B
        MvcResult linkRes = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/links", ws1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceNodeId\":\"" + nodeA + "\",\"targetNodeId\":\"" + nodeB + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceNodeId").value(nodeA.toString()))
                .andExpect(jsonPath("$.targetNodeId").value(nodeB.toString()))
                .andReturn();
        UUID linkId = UUID.fromString(objectMapper.readTree(linkRes.getResponse().getContentAsString()).get("id").asText());

        // Bidirectional discovery on both source and target nodes
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/links", ws1, nodeA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(linkId.toString()));
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/links", ws1, nodeB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(linkId.toString()));

        // Secondary task link: cannot link to primary node (409), cannot link cross-workspace (404)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/links", ws1, taskInA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeA + "\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/links", ws1, taskInA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeOtherWs + "\"}"))
                .andExpect(status().isNotFound());

        // Attach valid secondary link taskInA -> nodeB
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/links", ws1, taskInA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeB + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()));

        // Task detail includes linkedNodes
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws1, taskInA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedNodes.length()").value(1))
                .andExpect(jsonPath("$.linkedNodes[0].nodeId").value(nodeB.toString()));

        // Graph includes links, and NEITHER knowledge link NOR secondary task link alters effectiveTaskCount
        MvcResult graphRes = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/graph", ws1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links.length()").value(1))
                .andExpect(jsonPath("$.links[0].id").value(linkId.toString()))
                .andReturn();
        Map<UUID, JsonNode> nodesById = new HashMap<>();
        for (JsonNode n : objectMapper.readTree(graphRes.getResponse().getContentAsString()).get("nodes")) {
            nodesById.put(UUID.fromString(n.get("id").asText()), n);
        }
        assertThat(nodesById.get(nodeA).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(nodesById.get(nodeB).get("effectiveTaskCount").asLong()).isEqualTo(0);

        // Moving taskInA's primary node to nodeB automatically cleans up the overlapping secondary link
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", ws1, taskInA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeB + "\",\"parentTaskId\":null,\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws1, taskInA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedNodes.length()").value(0));

        // Delete knowledge link
        mockMvc.perform(delete("/api/v1/workspaces/{workspaceId}/links/{linkId}", ws1, linkId))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/graph", ws1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.links.length()").value(0));
    }

    @Test
    void nodeSubtreeTrashCascadesTasksAndRestoreEnforcesParentValidity() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Subtree Trash WS");
        UUID parentNode = createNode(ws, null, "Algorithms");
        UUID childNode = createNode(ws, parentNode, "Graphs");
        UUID siblingNode = createNode(ws, null, "Databases");
        UUID taskInChild = createTask(ws, childNode, "Implement Dijkstra", null);

        // Trash parentNode -> entire subtree (parentNode + childNode) and taskInChild enter Trash
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/trash", ws, parentNode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());

        // Tree and Graph only contain siblingNode; taskInChild disappears from tasks
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(siblingNode.toString()));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/graph", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes.length()").value(1))
                .andExpect(jsonPath("$.nodes[0].id").value(siblingNode.toString()));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Direct restore of childNode while parentNode is still in Trash must be rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/restore", ws, childNode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Direct restore of taskInChild while childNode is still in Trash must be rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/restore", ws, taskInChild)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Restore childNode explicitly to top-level (moveToRoot=true) -> succeeds and restores taskInChild
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/restore", ws, childNode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moveToRoot\":true,\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.version").value(2));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        Map<UUID, JsonNode> graphAfter = fetchGraphNodes(ws);
        assertThat(graphAfter).containsKey(childNode);
        assertThat(graphAfter.get(childNode).get("effectiveTaskCount").asLong()).isEqualTo(1);
    }

    @Test
    void taskArchiveAndPermanentDeleteRespectGraphStatsAndSubtaskCascade() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Archive & Delete WS");
        Map<String, UUID> statuses = fetchStatusIdsByCategory(ws);
        UUID node = createNode(ws, null, "Compilers");

        UUID doneTask = createTask(ws, node, "Lexer", statuses.get("done"));
        UUID todoTask = createTask(ws, node, "Parser", statuses.get("todo"));

        // Initially: effective=2, done=1, todo=1 -> purple
        Map<UUID, JsonNode> before = fetchGraphNodes(ws);
        assertThat(before.get(node).get("effectiveTaskCount").asLong()).isEqualTo(2);
        assertThat(before.get(node).get("doneCount").asLong()).isEqualTo(1);
        assertThat(before.get(node).get("todoCount").asLong()).isEqualTo(1);
        assertThat(before.get(node).get("defaultColorKey").asText()).isEqualTo("purple");

        // Archive doneTask -> still counts! Archive todoTask -> excluded! Node flips to green!
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/archive", ws, doneTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/archive", ws, todoTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").isNotEmpty());

        Map<UUID, JsonNode> afterArchive = fetchGraphNodes(ws);
        assertThat(afterArchive.get(node).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(afterArchive.get(node).get("doneCount").asLong()).isEqualTo(1);
        assertThat(afterArchive.get(node).get("todoCount").asLong()).isEqualTo(0);
        assertThat(afterArchive.get(node).get("defaultColorKey").asText()).isEqualTo("green");

        // Unarchive todoTask -> counts again!
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/unarchive", ws, todoTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").doesNotExist());

        Map<UUID, JsonNode> afterUnarchive = fetchGraphNodes(ws);
        assertThat(afterUnarchive.get(node).get("effectiveTaskCount").asLong()).isEqualTo(2);

        // Permanent delete removes task physically
        mockMvc.perform(delete("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, todoTask))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, todoTask))
                .andExpect(status().isNotFound());
    }

    @Test
    void activityLogsAreTransactionalOrderedDescPaginatedAndWorkspaceIsolated() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws1 = createWorkspace("Activity WS 1");
        UUID ws2 = createWorkspace("Activity WS 2");

        UUID node1 = createNode(ws1, null, "Topic 1");
        createTask(ws1, node1, "Task 1", null);
        createTask(ws1, node1, "Task 2", null);

        // Verify rollback leaves zero orphan activity log rows
        UUID rollbackEntityId = UUID.randomUUID();
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> txTemplate.executeWithoutResult(status -> {
            activityLogApi.recordUserRestActivity(
                    ws1, USER_A.id(), "test.rolled_back", "task", rollbackEntityId, Map.of("x", 1));
            throw new RuntimeException("Simulated business failure");
        })).isInstanceOf(RuntimeException.class);

        Integer rolledBackCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_logs WHERE entity_id = ?",
                Integer.class,
                rollbackEntityId
        );
        assertThat(rolledBackCount).isZero();

        // Cursor pagination on ws1 (4 actions: workspace.created, knowledge_node.created, task.created x2)
        MvcResult page1Res = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", ws1).param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty())
                .andExpect(jsonPath("$.items[0].actorType").value("user"))
                .andExpect(jsonPath("$.items[0].source").value("rest"))
                .andReturn();
        JsonNode page1 = objectMapper.readTree(page1Res.getResponse().getContentAsString());
        String nextCursor = page1.get("nextCursor").asText();

        MvcResult page2Res = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", ws1)
                        .param("limit", "2")
                        .param("cursor", nextCursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andReturn();
        JsonNode page2 = objectMapper.readTree(page2Res.getResponse().getContentAsString());

        // Ordering: newest first (task.created before knowledge_node.created before workspace.created)
        assertThat(page1.get("items").get(0).get("action").asText()).isEqualTo("task.created");
        assertThat(page2.get("items").get(1).get("action").asText()).isEqualTo("workspace.created");

        // Workspace isolation: ws2 only sees its own workspace.created
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", ws2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].workspaceId").value(ws2.toString()));

        // User B gets 404 on ws1 activities
        ACTIVE_USER.set(USER_B);
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", ws1))
                .andExpect(status().isNotFound());
    }

    @Test
    void restoreTaskPreservesParentSubtaskSameNodeInvariant() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Restore Parent-Subtask WS");
        UUID nodeA = createNode(ws, null, "Node A");
        UUID nodeB = createNode(ws, null, "Node B");

        UUID parentTaskId = createTask(ws, nodeA, "Parent Task", null);
        MvcResult subRes = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentTaskId\":\"" + parentTaskId + "\",\"title\":\"Child Subtask\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID subtaskId = UUID.fromString(objectMapper.readTree(subRes.getResponse().getContentAsString()).get("id").asText());

        // 1. Trash Node A -> parentTask and subtask both enter Trash (version 0 -> 1)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/trash", ws, nodeA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());

        // 2. Restore parentTask explicitly to Node B -> subtask must cascade-restore to Node B in the same transaction
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/restore", ws, parentTaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + nodeB + "\",\"version\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()))
                .andExpect(jsonPath("$.version").value(2));

        MvcResult detailAfterRestore = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, parentTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()))
                .andExpect(jsonPath("$.subtasks.length()").value(1))
                .andExpect(jsonPath("$.subtasks[0].id").value(subtaskId.toString()))
                .andExpect(jsonPath("$.subtasks[0].nodeId").value(nodeB.toString()))
                .andReturn();
        long subtaskVersion = objectMapper.readTree(detailAfterRestore.getResponse().getContentAsString())
                .get("subtasks").get(0).get("version").asLong();

        // 3. Subsequently restoring Node A must NOT break the parent-subtask same-node invariant (both stay in Node B)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/restore", ws, nodeA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, parentTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()))
                .andExpect(jsonPath("$.subtasks[0].nodeId").value(nodeB.toString()));

        // 4. Trash subtask individually, then try restoring with mismatched targetNodeId (Node A) -> 409 CONFLICT
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/trash", ws, subtaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + subtaskVersion + "}"))
                .andExpect(status().isOk());
        long trashedSubtaskVersion = subtaskVersion + 1;

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/restore", ws, subtaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetNodeId\":\"" + nodeA + "\",\"version\":" + trashedSubtaskVersion + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 5. Restore subtask without targetNodeId -> automatically lands in parent's current Node B
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/restore", ws, subtaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + trashedSubtaskVersion + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()));
    }

    private UUID createWorkspace(String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID ws, UUID parentId, String name) throws Exception {
        String parentJson = parentId == null ? "null" : "\"" + parentId + "\"";
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":" + parentJson + ",\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createTask(UUID ws, UUID nodeId, String title, UUID statusId) throws Exception {
        String nodeJson = nodeId == null ? "null" : "\"" + nodeId + "\"";
        String statusJson = statusId == null ? "null" : "\"" + statusId + "\"";
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":" + nodeJson + ",\"title\":\"" + title + "\",\"statusId\":" + statusJson + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private Map<String, UUID> fetchStatusIdsByCategory(UUID ws) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/statuses", ws))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, UUID> map = new HashMap<>();
        for (JsonNode node : objectMapper.readTree(res.getResponse().getContentAsString())) {
            map.put(node.get("category").asText(), UUID.fromString(node.get("id").asText()));
        }
        return map;
    }

    private Map<UUID, JsonNode> fetchGraphNodes(UUID ws) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/graph", ws))
                .andExpect(status().isOk())
                .andReturn();
        Map<UUID, JsonNode> map = new HashMap<>();
        for (JsonNode node : objectMapper.readTree(res.getResponse().getContentAsString()).get("nodes")) {
            map.put(UUID.fromString(node.get("id").asText()), node);
        }
        return map;
    }
}
