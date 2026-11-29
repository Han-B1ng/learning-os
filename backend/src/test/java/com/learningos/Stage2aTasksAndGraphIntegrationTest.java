package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.HashMap;
import java.util.Map;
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
class Stage2aTasksAndGraphIntegrationTest extends AbstractPostgresIntegrationTest {

    static final CurrentUser USER_A = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000301"),
            "stage2a-a@learningos.local",
            "Stage2a User A"
    );
    static final CurrentUser USER_B = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000302"),
            "stage2a-b@learningos.local",
            "Stage2a User B"
    );

    private static final ThreadLocal<CurrentUser> ACTIVE_USER = ThreadLocal.withInitial(() -> USER_A);

    @TestConfiguration
    static class SwitchableIdentityConfig {
        @Bean
        @Primary
        CurrentUserProvider stage2aSwitchableCurrentUserProvider() {
            return () -> Optional.ofNullable(ACTIVE_USER.get());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void resetUser() {
        ACTIVE_USER.set(USER_A);
    }

    @Test
    void statusesEndpointReturnsSixSeededStatusesAndRejectsUnauthorizedWorkspaceWith404() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Statuses WS");

        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/statuses", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[0].category").value("backlog"))
                .andExpect(jsonPath("$[0].isDefault").value(true))
                .andExpect(jsonPath("$[1].category").value("todo"))
                .andExpect(jsonPath("$[1].isDefault").value(false))
                .andExpect(jsonPath("$[5].category").value("canceled"))
                .andReturn();
        assertThat(objectMapper.readTree(res.getResponse().getContentAsString())).hasSize(6);

        ACTIVE_USER.set(USER_B);
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/statuses", ws))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void inboxOrganizeMovesTaskOutOfInboxAndIntoAncestorGraphStatistics() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Inbox To Graph WS");
        UUID rootNode = createNode(ws, null, "Systems", 0);
        UUID childNode = createNode(ws, rootNode, "Storage", 0);

        // Capture Inbox task
        MvcResult inboxRes = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/inbox", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Study LSM-Tree\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID taskId = UUID.fromString(objectMapper.readTree(inboxRes.getResponse().getContentAsString()).get("id").asText());

        // Before organize: task is in /inbox, not in /tasks (default includeInbox=false), and graph counts are 0
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/inbox", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks", ws).param("includeInbox", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        Map<UUID, JsonNode> graphBefore = fetchGraphByNodeId(ws);
        assertThat(graphBefore.get(rootNode).get("effectiveTaskCount").asLong()).isEqualTo(0);
        assertThat(graphBefore.get(childNode).get("effectiveTaskCount").asLong()).isEqualTo(0);

        // Organize Inbox task into childNode
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", ws, taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + childNode + "\",\"parentTaskId\":null,\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(childNode.toString()))
                .andExpect(jsonPath("$.version").value(1));

        // After organize: no longer in /inbox, now in /tasks, and counted by BOTH childNode and rootNode in /graph
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/inbox", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks", ws).param("nodeId", childNode.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(taskId.toString()));

        Map<UUID, JsonNode> graphAfter = fetchGraphByNodeId(ws);
        assertThat(graphAfter.get(childNode).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(graphAfter.get(childNode).get("backlogCount").asLong()).isEqualTo(1);
        assertThat(graphAfter.get(rootNode).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(graphAfter.get(rootNode).get("backlogCount").asLong()).isEqualTo(1);
    }

    @Test
    void parentSubtaskConstraintsCascadeMoveAndNoAutoComplete() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Subtask Rules WS");
        Map<String, UUID> statuses = fetchStatusIdsByCategory(ws);
        UUID nodeA = createNode(ws, null, "Node A", 0);
        UUID nodeB = createNode(ws, null, "Node B", 1);

        // Create parent task in Node A (defaults to 'todo')
        UUID parentId = createTask(ws, nodeA, null, "Parent Task", null);

        // 1. Cross-node subtask creation rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeB + "\",\"parentTaskId\":\"" + parentId + "\",\"title\":\"Bad Cross-Node Subtask\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 2. Valid subtask inheriting parent's nodeId when nodeId is omitted
        UUID subtaskId = createTask(ws, null, parentId, "Subtask 1", null);
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, parentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtasks.length()").value(1))
                .andExpect(jsonPath("$.subtasks[0].id").value(subtaskId.toString()))
                .andExpect(jsonPath("$.subtasks[0].nodeId").value(nodeA.toString()));

        // 3. Second-level nesting rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentTaskId\":\"" + subtaskId + "\",\"title\":\"Nested Level 2\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 4. Moving parent with active subtasks back to Inbox rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", ws, parentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":null,\"parentTaskId\":null,\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 5. Moving parent task from Node A to Node B cascades subtask's nodeId in the same transaction
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", ws, parentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeB + "\",\"parentTaskId\":null,\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()))
                .andExpect(jsonPath("$.version").value(1));

        MvcResult detailAfterMove = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, parentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeB.toString()))
                .andExpect(jsonPath("$.subtasks[0].nodeId").value(nodeB.toString()))
                .andReturn();
        long subtaskVersionAfterCascade = objectMapper.readTree(detailAfterMove.getResponse().getContentAsString())
                .get("subtasks").get(0).get("version").asLong();

        // 6. Marking all subtasks done does NOT auto-complete parent AND does NOT increase effectiveTaskCount
        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, subtaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"statusId\":\"" + statuses.get("done") + "\",\"version\":" + subtaskVersionAfterCascade + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(statuses.get("done").toString()));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", ws, parentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(statuses.get("todo").toString()));

        Map<UUID, JsonNode> graph = fetchGraphByNodeId(ws);
        assertThat(graph.get(nodeA).get("effectiveTaskCount").asLong()).isEqualTo(0);
        assertThat(graph.get(nodeB).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(graph.get(nodeB).get("doneCount").asLong()).isEqualTo(0);
        assertThat(graph.get(nodeB).get("todoCount").asLong()).isEqualTo(1);
    }

    @Test
    void graphStatisticsAndColorPriorityMatchDec012AndDec030() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID ws = createWorkspace("Graph Stats WS");
        Map<String, UUID> statuses = fetchStatusIdsByCategory(ws);

        UUID emptyNode = createNode(ws, null, "Empty Node", 0);
        UUID greenNode = createNode(ws, null, "Green Node", 1);
        UUID reviewNode = createNode(ws, null, "Review Node", 2);
        UUID parentWithActiveChild = createNode(ws, null, "Parent Empty", 3);
        UUID activeChild = createNode(ws, parentWithActiveChild, "Active Child", 0);

        // 1. Empty node: effectiveTaskCount=0, completionRate=null, gray
        Map<UUID, JsonNode> initialGraph = fetchGraphByNodeId(ws);
        assertThat(initialGraph.get(emptyNode).get("effectiveTaskCount").asLong()).isEqualTo(0);
        assertThat(initialGraph.get(emptyNode).get("completionRate").isNull()).isTrue();
        assertThat(initialGraph.get(emptyNode).get("defaultColorKey").asText()).isEqualTo("gray");

        // 2. All done + canceled task -> green (canceled excluded from numerator & denominator)
        createTask(ws, greenNode, null, "Done Task 1", statuses.get("done"));
        createTask(ws, greenNode, null, "Canceled Task", statuses.get("canceled"));
        // Also test archived rules: archived done counts, archived todo excluded
        UUID archivedDone = createTask(ws, greenNode, null, "Archived Done", statuses.get("done"));
        UUID archivedTodo = createTask(ws, greenNode, null, "Archived Todo", statuses.get("todo"));
        jdbcTemplate.update("UPDATE tasks SET archived_at = NOW() WHERE id IN (?, ?)", archivedDone, archivedTodo);

        Map<UUID, JsonNode> greenGraph = fetchGraphByNodeId(ws);
        assertThat(greenGraph.get(greenNode).get("effectiveTaskCount").asLong()).isEqualTo(2);
        assertThat(greenGraph.get(greenNode).get("doneCount").asLong()).isEqualTo(2);
        assertThat(greenGraph.get(greenNode).get("completionRate").asDouble()).isEqualTo(1.0);
        assertThat(greenGraph.get(greenNode).get("defaultColorKey").asText()).isEqualTo("green");

        // 3. Add 1 assigned backlog task to greenNode -> flips from green to purple (DEC-030)
        createTask(ws, greenNode, null, "Backlog Task", statuses.get("backlog"));
        Map<UUID, JsonNode> purpleGraph = fetchGraphByNodeId(ws);
        assertThat(purpleGraph.get(greenNode).get("effectiveTaskCount").asLong()).isEqualTo(3);
        assertThat(purpleGraph.get(greenNode).get("doneCount").asLong()).isEqualTo(2);
        assertThat(purpleGraph.get(greenNode).get("backlogCount").asLong()).isEqualTo(1);
        assertThat(purpleGraph.get(greenNode).get("defaultColorKey").asText()).isEqualTo("purple");

        // 4. Review without in_progress -> yellow
        createTask(ws, reviewNode, null, "Review Task", statuses.get("review"));
        Map<UUID, JsonNode> reviewGraph = fetchGraphByNodeId(ws);
        assertThat(reviewGraph.get(reviewNode).get("defaultColorKey").asText()).isEqualTo("yellow");

        // 5. Child has in_progress -> empty parent aggregates subtree and shows blue
        createTask(ws, activeChild, null, "In Progress Child Task", statuses.get("in_progress"));
        Map<UUID, JsonNode> blueGraph = fetchGraphByNodeId(ws);
        assertThat(blueGraph.get(activeChild).get("defaultColorKey").asText()).isEqualTo("blue");
        assertThat(blueGraph.get(parentWithActiveChild).get("effectiveTaskCount").asLong()).isEqualTo(1);
        assertThat(blueGraph.get(parentWithActiveChild).get("inProgressCount").asLong()).isEqualTo(1);
        assertThat(blueGraph.get(parentWithActiveChild).get("defaultColorKey").asText()).isEqualTo("blue");
    }

    @Test
    void tenantIsolationAndOptimisticLockingApplyToTasksAndGraph() throws Exception {
        ACTIVE_USER.set(USER_A);
        UUID wsA = createWorkspace("Isolated Stage2a WS");
        UUID nodeA = createNode(wsA, null, "Node A", 0);
        UUID taskA = createTask(wsA, nodeA, null, "Task A", null);

        // Optimistic lock on PATCH /tasks/{taskId}: version 0 -> 1 succeeds; stale version 0 -> 409
        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", wsA, taskA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Task A v1\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", wsA, taskA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Stale Task A\",\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", wsA, taskA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":null,\"parentTaskId\":null,\"version\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // User B gets 404 on every Stage 2a endpoint
        ACTIVE_USER.set(USER_B);
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks", wsA)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", wsA, taskA)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", wsA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeA + "\",\"title\":\"Hijack\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", wsA, taskA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hijack\",\"version\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize", wsA, taskA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":null,\"parentTaskId\":null,\"version\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/graph", wsA)).andExpect(status().isNotFound());
    }

    private UUID createWorkspace(String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID ws, UUID parentId, String name, int sort) throws Exception {
        String parentJson = parentId == null ? "null" : "\"" + parentId + "\"";
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentId\":" + parentJson + ",\"name\":\"" + name + "\",\"sort\":" + sort + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createTask(UUID ws, UUID nodeId, UUID parentTaskId, String title, UUID statusId) throws Exception {
        String nodeJson = nodeId == null ? "null" : "\"" + nodeId + "\"";
        String parentJson = parentTaskId == null ? "null" : "\"" + parentTaskId + "\"";
        String statusJson = statusId == null ? "null" : "\"" + statusId + "\"";
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":" + nodeJson + ",\"parentTaskId\":" + parentJson
                                + ",\"title\":\"" + title + "\",\"statusId\":" + statusJson + "}"))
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

    private Map<UUID, JsonNode> fetchGraphByNodeId(UUID ws) throws Exception {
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
