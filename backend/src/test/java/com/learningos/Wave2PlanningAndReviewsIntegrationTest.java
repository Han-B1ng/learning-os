package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Wave2PlanningAndReviewsIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void cycleCrudAttachRolloverAndGraphInvariantsHold() throws Exception {
        UUID ws = createWorkspace("Wave2 Cycles Lab", "w2c");
        Map<String, UUID> statusByCategory = fetchStatusMap(ws);

        UUID nodeId = createNode(ws, "Compilers");
        UUID todoTaskId = createTask(ws, nodeId, "Read Lexer Chapter", statusByCategory.get("todo"));
        UUID doneTaskId = createTask(ws, nodeId, "Setup AST Tests", statusByCategory.get("done"));
        UUID canceledTaskId = createTask(ws, nodeId, "Skip Old Parser", statusByCategory.get("canceled"));

        // Capture graph baseline before planning
        JsonNode graphBefore = getGraph(ws);
        long effectiveBefore = findGraphNode(graphBefore, nodeId).get("effectiveTaskCount").asLong();
        assertThat(effectiveBefore).isEqualTo(2); // todo + done (canceled excluded)

        // Create Cycle 1 (active) & Cycle 2 (upcoming)
        UUID cycle1Id = createCycle(ws, "Sprint 1", "Finish front-end", "2026-12-01", "2026-12-14", "active");
        UUID cycle2Id = createCycle(ws, "Sprint 2", "IR generation", "2026-12-15", "2026-12-28", "upcoming");

        // Invalid date range rejected with 400
        mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Bad Dates",
                                "startDate", "2026-12-20",
                                "endDate", "2026-12-10"
                        ))))
                .andExpect(status().isBadRequest());

        // Attach tasks idempotently to Cycle 1
        mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles/{cycleId}/tasks", ws, cycle1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "taskIds", List.of(todoTaskId, doneTaskId, canceledTaskId, todoTaskId)
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTaskCount").value(3))
                .andExpect(jsonPath("$.doneTaskCount").value(1));

        // Rollover Cycle 1 -> Cycle 2 with markSourceCompleted=true
        mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles/{cycleId}/rollover", ws, cycle1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetCycleId", cycle2Id,
                                "markSourceCompleted", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rolledOverCount").value(1))
                .andExpect(jsonPath("$.sourceStatus").value("completed"));

        // Second rollover is idempotent (0 newly rolled over)
        mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles/{cycleId}/rollover", ws, cycle1Id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetCycleId", cycle2Id,
                                "markSourceCompleted", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rolledOverCount").value(0));

        // Verify Cycle 2 has only todoTaskId (done & canceled were not rolled over)
        MvcResult listCyclesRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/cycles", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode cycles = objectMapper.readTree(listCyclesRes.getResponse().getContentAsString());
        JsonNode cycle2 = findById(cycles, cycle2Id);
        assertThat(cycle2.get("totalTaskCount").asInt()).isEqualTo(1);
        assertThat(cycle2.get("tasks").get(0).get("id").asText()).isEqualTo(todoTaskId.toString());

        // Verify original task nodeId and graph effectiveTaskCount are completely unchanged
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{taskId}", ws, todoTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(nodeId.toString()));
        JsonNode graphAfter = getGraph(ws);
        assertThat(findGraphNode(graphAfter, nodeId).get("effectiveTaskCount").asLong()).isEqualTo(effectiveBefore);

        // Detach task and delete cycle
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/cycles/{cycleId}/tasks/{taskId}", ws, cycle2Id, todoTaskId))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/cycles/{cycleId}", ws, cycle2Id))
                .andExpect(status().isNoContent());
    }

    @Test
    void milestoneRequiresExplicitHumanConfirmationEvenWhenAllTasksDone() throws Exception {
        UUID ws = createWorkspace("Wave2 Milestones Lab", "w2m");
        Map<String, UUID> statusByCategory = fetchStatusMap(ws);

        UUID nodeId = createNode(ws, "Database Internals");
        UUID doneTaskId = createTask(ws, nodeId, "Implement B+Tree Split", statusByCategory.get("done"));

        MvcResult createRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/milestones", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Storage Engine Ready",
                                "description", "Pass all crash recovery tests",
                                "targetDate", "2026-12-31",
                                "sort", 10
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.completedAt").isEmpty())
                .andReturn();
        JsonNode created = objectMapper.readTree(createRes.getResponse().getContentAsString());
        UUID milestoneId = UUID.fromString(created.get("id").asText());

        // Attach a 100% done task -> milestone MUST still NOT auto-complete
        mockMvc.perform(post("/api/v1/workspaces/{ws}/milestones/{id}/tasks", ws, milestoneId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("taskIds", List.of(doneTaskId)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTaskCount").value(1))
                .andExpect(jsonPath("$.doneTaskCount").value(1))
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.completedAt").isEmpty());

        // Explicitly confirm milestone completion
        MvcResult confirmRes = mockMvc.perform(patch("/api/v1/workspaces/{ws}/milestones/{id}", ws, milestoneId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "version", 0,
                                "completed", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andReturn();
        long nextVersion = objectMapper.readTree(confirmRes.getResponse().getContentAsString()).get("version").asLong();

        // Explicitly unconfirm milestone
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/milestones/{id}", ws, milestoneId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "version", nextVersion,
                                "completed", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(false))
                .andExpect(jsonPath("$.completedAt").isEmpty());
    }

    @Test
    void reviewRecordsValidateTargetFilterDueBeforeAndNeverResetDoneTask() throws Exception {
        UUID ws = createWorkspace("Wave2 Reviews Lab", "w2r");
        Map<String, UUID> statusByCategory = fetchStatusMap(ws);

        UUID nodeId = createNode(ws, "Raft Consensus");
        UUID doneTaskId = createTask(ws, nodeId, "Derive Leader Completeness", statusByCategory.get("done"));

        // Neither nodeId nor taskId -> 400
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("outcome", "solid"))))
                .andExpect(status().isBadRequest());

        // Both nodeId and taskId -> 400
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId,
                                "taskId", doneTaskId,
                                "outcome", "solid"
                        ))))
                .andExpect(status().isBadRequest());

        LocalDate today = LocalDate.now();
        LocalDate future = today.plusDays(14);

        // Create a 'revisit' review on the DONE task with due date = today
        MvcResult taskReviewRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "taskId", doneTaskId,
                                "outcome", "revisit",
                                "note", "Need to re-explain Figure 8 log commitment rule in plain words.",
                                "nextReviewDate", today.toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").value(doneTaskId.toString()))
                .andExpect(jsonPath("$.outcome").value("revisit"))
                .andReturn();
        UUID taskReviewId = UUID.fromString(
                objectMapper.readTree(taskReviewRes.getResponse().getContentAsString()).get("id").asText()
        );

        // Task status MUST still be 'done' (never reset by review_records)
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{taskId}", ws, doneTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(statusByCategory.get("done").toString()));

        // Create a 'solid' review on the knowledge node with due date = +14 days
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId,
                                "outcome", "solid",
                                "note", "Can explain leader election and quorum intersection from memory.",
                                "nextReviewDate", future.toString()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nodeId").value(nodeId.toString()))
                .andExpect(jsonPath("$.nodeName").value("Raft Consensus"));

        // Filter dueBefore=today returns only the task review
        mockMvc.perform(get("/api/v1/workspaces/{ws}/reviews", ws)
                        .param("dueBefore", today.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(taskReviewId.toString()));

        // Filter by nodeId returns only the node review
        mockMvc.perform(get("/api/v1/workspaces/{ws}/reviews", ws)
                        .param("nodeId", nodeId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nodeId").value(nodeId.toString()));

        // Delete review
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/reviews/{id}", ws, taskReviewId))
                .andExpect(status().isNoContent());
    }

    @Test
    void crossWorkspaceIsolationIsEnforced() throws Exception {
        UUID wsA = createWorkspace("Wave2 Isolation A", "w2a");
        UUID wsB = createWorkspace("Wave2 Isolation B", "w2b");
        Map<String, UUID> statusB = fetchStatusMap(wsB);

        UUID nodeB = createNode(wsB, "Other Workspace Node");
        UUID taskB = createTask(wsB, nodeB, "Other Workspace Task", statusB.get("todo"));
        UUID cycleA = createCycle(wsA, "Cycle A", null, "2026-12-01", "2026-12-07", "active");

        // Attaching task from wsB into wsA's cycle -> 404
        mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles/{cycleId}/tasks", wsA, cycleA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("taskIds", List.of(taskB)))))
                .andExpect(status().isNotFound());

        // Creating review in wsA targeting nodeB or taskB -> 404
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", wsA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nodeId", nodeB, "outcome", "solid"))))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", wsA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("taskId", taskB, "outcome", "fuzzy"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void mcpToolsAndSseEventsWorkEndToEnd() throws Exception {
        UUID ws = createWorkspace("Wave2 MCP SSE Lab", "w2mcp");
        Map<String, UUID> statusMap = fetchStatusMap(ws);
        UUID nodeId = createNode(ws, "Distributed Consensus");
        UUID taskId = createTask(ws, nodeId, "Study Paxos Made Simple", statusMap.get("todo"));

        // Create AI connection with read + write + organize permissions
        MvcResult connRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Wave2 Planner Agent",
                                "provider", "chatgpt",
                                "workspaceIds", List.of(ws),
                                "permissions", List.of("read", "write", "organize")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(connRes.getResponse().getContentAsString()).get("plainTextToken").asText();

        // Open SSE stream for workspace
        MvcResult sseResult = mockMvc.perform(get("/api/v1/workspaces/{ws}/events", ws))
                .andExpect(request().asyncStarted())
                .andReturn();

        // 1. MCP manage_planning_item: create cycle
        JsonNode createCyclePayload = callMcpTool(token, "manage_planning_item", Map.of(
                "workspaceId", ws.toString(),
                "targetType", "cycle",
                "action", "create",
                "name", "MCP Sprint 1",
                "goal", "Consensus papers",
                "startDate", "2026-12-01",
                "endDate", "2026-12-14"
        ));
        UUID cycleId = UUID.fromString(createCyclePayload.get("id").asText());

        // 2. MCP manage_planning_item: attach task
        JsonNode attachPayload = callMcpTool(token, "manage_planning_item", Map.of(
                "workspaceId", ws.toString(),
                "targetType", "cycle",
                "action", "attach_tasks",
                "itemId", cycleId.toString(),
                "taskIds", List.of(taskId.toString())
        ));
        assertThat(attachPayload.get("totalTaskCount").asInt()).isEqualTo(1);

        // 3. MCP manage_planning_item: create milestone
        JsonNode createMilestonePayload = callMcpTool(token, "manage_planning_item", Map.of(
                "workspaceId", ws.toString(),
                "targetType", "milestone",
                "action", "create",
                "name", "Consensus Mastery Checkpoint",
                "targetDate", "2026-12-30"
        ));
        assertThat(createMilestonePayload.get("completed").asBoolean()).isFalse();

        // 4. MCP record_learning_review
        JsonNode reviewPayload = callMcpTool(token, "record_learning_review", Map.of(
                "workspaceId", ws.toString(),
                "nodeId", nodeId.toString(),
                "outcome", "fuzzy",
                "note", "Need to review phase 2a promise invariants.",
                "nextReviewDate", "2026-12-12"
        ));
        assertThat(reviewPayload.get("outcome").asText()).isEqualTo("fuzzy");

        // 5. MCP list_planning_horizon
        JsonNode horizon = callMcpTool(token, "list_planning_horizon", Map.of(
                "workspaceId", ws.toString(),
                "dueBefore", "2026-12-15"
        ));
        assertThat(horizon.get("cycles")).hasSize(1);
        assertThat(horizon.get("milestones")).hasSize(1);
        assertThat(horizon.get("reviews")).hasSize(1);

        // Verify SSE stream received workspace_changed events for all 3 entity types
        String sseBody = sseResult.getResponse().getContentAsString();
        assertThat(sseBody).contains("event:connected");
        assertThat(sseBody).contains("event:workspace_changed");
        assertThat(sseBody).contains("\"entityType\":\"learning_cycle\"");
        assertThat(sseBody).contains("\"entityType\":\"learning_milestone\"");
        assertThat(sseBody).contains("\"entityType\":\"review_record\"");
    }

    // ---- Helpers ----

    private UUID createWorkspace(String name, String slug) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "slug", slug))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private Map<String, UUID> fetchStatusMap(UUID workspaceId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/statuses", workspaceId))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arr = objectMapper.readTree(res.getResponse().getContentAsString());
        Map<String, UUID> map = new LinkedHashMap<>();
        for (JsonNode s : arr) {
            map.putIfAbsent(s.get("category").asText(), UUID.fromString(s.get("id").asText()));
        }
        return map;
    }

    private UUID createNode(UUID workspaceId, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createTask(UUID workspaceId, UUID nodeId, String title, UUID statusId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId,
                                "title", title,
                                "statusId", statusId
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createCycle(
            UUID workspaceId,
            String name,
            String goal,
            String startDate,
            String endDate,
            String status
    ) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        if (goal != null) {
            body.put("goal", goal);
        }
        body.put("startDate", startDate);
        body.put("endDate", endDate);
        body.put("status", status);
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/cycles", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private JsonNode getGraph(UUID workspaceId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/graph", workspaceId))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode findGraphNode(JsonNode graph, UUID nodeId) {
        for (JsonNode n : graph.get("nodes")) {
            if (nodeId.toString().equals(n.get("id").asText())) {
                return n;
            }
        }
        throw new AssertionError("Node not found in graph: " + nodeId);
    }

    private JsonNode findById(JsonNode arr, UUID id) {
        for (JsonNode item : arr) {
            if (id.toString().equals(item.get("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("Item not found: " + id);
    }

    private JsonNode callMcpTool(String bearerToken, String toolName, Map<String, Object> arguments) throws Exception {
        Map<String, Object> rpc = Map.of(
                "jsonrpc", "2.0",
                "id", UUID.randomUUID().toString(),
                "method", "tools/call",
                "params", Map.of("name", toolName, "arguments", arguments)
        );
        MvcResult res = mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rpc)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(false))
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        String textPayload = root.path("result").path("content").get(0).path("text").asText();
        return objectMapper.readTree(textPayload);
    }
}
