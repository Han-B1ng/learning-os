package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.mcp.service.AiConnectionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Stage4AiConnectionsAndMcpIntegrationTest extends AbstractPostgresIntegrationTest {

    static final CurrentUser USER_A = new CurrentUser(
            UUID.fromString("01900000-0000-7000-8000-000000000501"),
            "stage4-a@learningos.local",
            "Stage4 User A"
    );

    private static final ThreadLocal<CurrentUser> ACTIVE_USER = ThreadLocal.withInitial(() -> USER_A);

    @TestConfiguration
    static class SwitchableIdentityConfig {
        @Bean
        @Primary
        CurrentUserProvider stage4SwitchableCurrentUserProvider() {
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
    void tokenSecurityRevocationExpirationAndNoFallbackOnMcp() throws Exception {
        UUID ws = createWorkspace("Token Security WS");

        // 1. Even in test profile, /mcp without Bearer token must return 401 (never falls back to fixed test user)
        mockMvc.perform(post("/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}"))
                .andExpect(status().isUnauthorized());

        // 2. Create connection -> plainTextToken returned once; DB stores only prefix + sha256
        MvcResult createRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ChatGPT\",\"provider\":\"chatgpt\",\"workspaceIds\":[\"" + ws + "\"],\"permissions\":[\"read\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plainTextToken").isNotEmpty())
                .andExpect(jsonPath("$.connection.tokenPrefix").isNotEmpty())
                .andReturn();
        JsonNode created = objectMapper.readTree(createRes.getResponse().getContentAsString());
        String token = created.get("plainTextToken").asText();
        UUID connId = UUID.fromString(created.get("connection").get("id").asText());
        assertThat(token).startsWith("los_mcp_");

        // DB must not contain plaintext token
        String storedHash = jdbcTemplate.queryForObject(
                "SELECT token_sha256 FROM ai_connections WHERE id = ?", String.class, connId);
        assertThat(storedHash).isEqualTo(AiConnectionService.sha256Hex(token));
        assertThat(storedHash).doesNotContain(token);

        // GET /api/v1/ai-connections must never expose plaintext token or sha256
        MvcResult listRes = mockMvc.perform(get("/api/v1/ai-connections"))
                .andExpect(status().isOk())
                .andReturn();
        String listBody = listRes.getResponse().getContentAsString();
        assertThat(listBody).doesNotContain(token);
        assertThat(listBody).doesNotContain(storedHash);

        // Valid token works on /mcp
        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"ping\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").isMap());

        // 3. Valid AI token must be rejected on /api/v1/ai-connections (cannot manage auth or masquerade as user)
        mockMvc.perform(get("/api/v1/ai-connections")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // 4. Revoke -> immediate 401 on /mcp
        mockMvc.perform(post("/api/v1/ai-connections/{connectionId}/revoke", connId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedAt").isNotEmpty());

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"ping\"}"))
                .andExpect(status().isUnauthorized());

        // 5. Expired token -> 401 on /mcp
        Instant past = Instant.now().minusSeconds(60);
        MvcResult expRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Expired\",\"provider\":\"grok\",\"workspaceIds\":[\"" + ws + "\"],\"permissions\":[\"read\"],\"expiresAt\":\"" + past + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String expiredToken = objectMapper.readTree(expRes.getResponse().getContentAsString()).get("plainTextToken").asText();

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"ping\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readOnlyConnectionOnlySeesReadToolsAndCannotInvokeWriteTools() throws Exception {
        UUID ws = createWorkspace("ReadOnly MCP WS");
        String token = createConnection("ReadOnly Bot", "chatgpt", List.of(ws), List.of("read")).token();

        // tools/list exposes only read tools
        MvcResult listToolsRes = mcpCall(token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        JsonNode tools = objectMapper.readTree(listToolsRes.getResponse().getContentAsString()).get("result").get("tools");
        List<String> toolNames = new ArrayList<>();
        for (JsonNode t : tools) {
            toolNames.add(t.get("name").asText());
        }
        assertThat(toolNames).containsExactlyInAnyOrder(
                "list_workspaces", "get_knowledge_tree", "get_local_graph", "search_tasks", "get_task_detail",
                "list_workflow_statuses", "list_activities", "list_planning_horizon", "get_effective_node_workflow",
                "search_knowledge", "batch_get_knowledge");

        // Forced tools/call for capture_inbox is rejected with -32003 and writes nothing to DB
        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"capture_inbox\",\"arguments\":{\"workspaceId\":\"" + ws + "\",\"title\":\"Should be blocked\"}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32003));

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"update_task\",\"arguments\":{\"workspaceId\":\"" + ws + "\",\"taskId\":\"" + UUID.randomUUID() + "\",\"version\":0,\"title\":\"Blocked\"}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32003));

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toolCallBody("add_progress_comment", Map.of(
                                "workspaceId", ws, "taskId", UUID.randomUUID(), "body", "Read-only comment"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.code").value(-32003));

        Integer taskCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tasks WHERE workspace_id = ?", Integer.class, ws);
        assertThat(taskCount).isZero();
    }

    @Test
    void sameUserMultiWorkspaceIsolationBlocksUnauthorizedWorkspaceInMcp() throws Exception {
        UUID wsA = createWorkspace("Authorized WS A");
        UUID wsB = createWorkspace("Unauthorized WS B");
        createNode(wsB, "Secret Node in B");

        String token = createConnection("Scoped Bot", "chatgpt", List.of(wsA), List.of("read", "capture")).token();

        // list_workspaces only sees wsA
        MvcResult wsListRes = mcpCall(token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"list_workspaces\",\"arguments\":{}}}");
        JsonNode wsListPayload = extractToolResultJson(wsListRes);
        assertThat(wsListPayload).hasSize(1);
        assertThat(wsListPayload.get(0).get("id").asText()).isEqualTo(wsA.toString());

        // get_knowledge_tree on wsB is rejected (isError: true, NOT_FOUND)
        MvcResult treeBRes = mcpCall(token, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"get_knowledge_tree\",\"arguments\":{\"workspaceId\":\"" + wsB + "\"}}}");
        JsonNode treeBResult = objectMapper.readTree(treeBRes.getResponse().getContentAsString()).get("result");
        assertThat(treeBResult.get("isError").asBoolean()).isTrue();
        assertThat(treeBResult.get("content").get(0).get("text").asText()).contains("NOT_FOUND");

        JsonNode statuses = toolResult(token, "list_workflow_statuses", Map.of("workspaceId", wsA));
        assertThat(statuses).hasSize(6);
        assertThat(statuses.get(0).fieldNames())
                .toIterable().contains("id", "name", "color", "category", "sort", "isDefault");
        JsonNode tree = toolResult(token, "get_knowledge_tree", Map.of("workspaceId", wsA));
        assertThat(tree.path("statuses")).isEqualTo(statuses);
        assertToolError(token, "list_workflow_statuses", Map.of("workspaceId", wsB), "NOT_FOUND");
        assertToolError(token, "list_activities", Map.of("workspaceId", wsB), "NOT_FOUND");

        // capture_inbox on wsB is rejected and writes zero rows to wsB
        MvcResult capBRes = mcpCall(token, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"capture_inbox\",\"arguments\":{\"workspaceId\":\"" + wsB + "\",\"title\":\"Cross-WS Inject\"}}}");
        JsonNode capBResult = objectMapper.readTree(capBRes.getResponse().getContentAsString()).get("result");
        assertThat(capBResult.get("isError").asBoolean()).isTrue();

        Integer wsBTasks = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tasks WHERE workspace_id = ?", Integer.class, wsB);
        assertThat(wsBTasks).isZero();
    }

    @Test
    void endToEndMcpReadWriteConflictAndAiActivityAuditTrail() throws Exception {
        UUID wsA = createWorkspace("E2E MCP WS");
        UUID nodeA = createNode(wsA, "Distributed Systems");

        CreatedConn conn = createConnection(
                "Full Study Bot", "chatgpt", List.of(wsA), List.of("read", "capture", "write", "organize"));

        // 1. initialize + notifications/initialized
        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + conn.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-03-26\",\"clientInfo\":{\"name\":\"test\",\"version\":\"1.0\"}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.capabilities.tools").isMap());

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + conn.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}"))
                .andExpect(status().isAccepted());

        // 2. capture_inbox
        MvcResult capRes = mcpCall(conn.token(),
                "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"capture_inbox\",\"arguments\":{\"workspaceId\":\"" + wsA + "\",\"title\":\"Read Paxos Made Simple\"}}}");
        JsonNode captured = extractToolResultJson(capRes);
        UUID taskId = UUID.fromString(captured.get("id").asText());
        assertThat(captured.get("version").asLong()).isEqualTo(0);
        assertThat(captured.get("workspaceId").asText()).isEqualTo(wsA.toString());

        // 3. organize_task (Inbox -> nodeA, version 0 -> 1)
        MvcResult orgRes = mcpCall(conn.token(),
                "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"organize_task\",\"arguments\":{\"workspaceId\":\"" + wsA + "\",\"taskId\":\"" + taskId + "\",\"nodeId\":\"" + nodeA + "\",\"version\":0}}}");
        JsonNode organized = extractToolResultJson(orgRes);
        assertThat(organized.get("nodeId").asText()).isEqualTo(nodeA.toString());
        assertThat(organized.get("version").asLong()).isEqualTo(1);

        // 4. update_task with stale version 0 -> CONFLICT (isError: true)
        MvcResult staleRes = mcpCall(conn.token(),
                "{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"update_task\",\"arguments\":{\"workspaceId\":\"" + wsA + "\",\"taskId\":\"" + taskId + "\",\"title\":\"Stale Edit\",\"version\":0}}}");
        JsonNode staleResult = objectMapper.readTree(staleRes.getResponse().getContentAsString()).get("result");
        assertThat(staleResult.get("isError").asBoolean()).isTrue();
        assertThat(staleResult.get("content").get(0).get("text").asText()).contains("CONFLICT");

        // 5. update_task with current version 1 -> succeeds (version 1 -> 2)
        MvcResult updRes = mcpCall(conn.token(),
                "{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"tools/call\",\"params\":{\"name\":\"update_task\",\"arguments\":{\"workspaceId\":\"" + wsA + "\",\"taskId\":\"" + taskId + "\",\"title\":\"Read Paxos Made Simple (Annotated)\",\"version\":1}}}");
        JsonNode updated = extractToolResultJson(updRes);
        assertThat(updated.get("title").asText()).isEqualTo("Read Paxos Made Simple (Annotated)");
        assertThat(updated.get("version").asLong()).isEqualTo(2);

        // 6. Activity audit trail records actorType="ai", source="mcp", aiConnectionId=conn.id, and NO plaintext token
        MvcResult actRes = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", wsA).param("limit", "10"))
                .andExpect(status().isOk())
                .andReturn();
        String actBody = actRes.getResponse().getContentAsString();
        assertThat(actBody).doesNotContain(conn.token());

        JsonNode items = objectMapper.readTree(actBody).get("items");
        List<JsonNode> aiItems = new ArrayList<>();
        for (JsonNode item : items) {
            if ("ai".equals(item.get("actorType").asText())) {
                aiItems.add(item);
            }
        }
        assertThat(aiItems).hasSize(3); // task.created, task.organized, task.updated
        for (JsonNode aiItem : aiItems) {
            assertThat(aiItem.get("source").asText()).isEqualTo("mcp");
            assertThat(aiItem.get("aiConnectionId").asText()).isEqualTo(conn.id().toString());
        }
    }

    @Test
    void progressCommentsReachTheFilteredTimelineWithActorAndMarkdownIntact() throws Exception {
        UUID workspaceId = createWorkspace("Progress Comments");
        UUID nodeId = createNode(workspaceId, "Query Planning");
        JsonNode task = createTask(workspaceId, nodeId, "Read execution plans");
        UUID taskId = UUID.fromString(task.path("id").asText());
        CreatedConn connection = createConnection(
                "Progress Bot", "chatgpt", List.of(workspaceId), List.of("read", "capture"));
        String markdown = "## 今日实验\n\n- 比较 `EXPLAIN` 结果。\n- 验收待完成。";

        MvcResult toolsResponse = mcpCall(connection.token(), """
                {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                """);
        JsonNode tools = objectMapper.readTree(toolsResponse.getResponse().getContentAsString()).at("/result/tools");
        JsonNode schema = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> "add_progress_comment".equals(tool.path("name").asText()))
                .findFirst().orElseThrow().path("inputSchema");
        assertThat(schema.fieldNames()).toIterable().doesNotContain("oneOf", "anyOf", "allOf");
        assertThat(objectMapper.convertValue(schema.path("required"), String[].class))
                .containsExactly("workspaceId", "body");
        assertThat(schema.path("properties").fieldNames()).toIterable().contains("taskId", "nodeId");

        JsonNode aiComment = toolResult(connection.token(), "add_progress_comment", Map.of(
                "workspaceId", workspaceId, "taskId", taskId, "nodeId", "", "body", "  " + markdown + "\n"
        ));
        assertThat(aiComment.path("id").asText()).isNotBlank();
        assertThat(aiComment.path("entityType").asText()).isEqualTo("task");
        assertThat(aiComment.path("entityId").asText()).isEqualTo(taskId.toString());
        assertThat(aiComment.path("summary").path("identifier").asText()).isEqualTo(task.path("identifier").asText());
        assertThat(aiComment.path("summary").path("title").asText()).isEqualTo("Read execution plans");

        MvcResult taskFeed = mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", workspaceId)
                        .param("entityType", "task")
                        .param("entityId", taskId.toString())
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].action").value("task.commented"))
                .andExpect(jsonPath("$.items[0].actorType").value("ai"))
                .andExpect(jsonPath("$.items[0].source").value("mcp"))
                .andExpect(jsonPath("$.items[0].aiConnectionId").value(connection.id().toString()))
                .andExpect(jsonPath("$.items[0].summary.body").value(markdown))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andReturn();
        String taskFeedBody = taskFeed.getResponse().getContentAsString();
        assertThat(taskFeedBody).doesNotContain(connection.token());
        JsonNode taskPage = objectMapper.readTree(taskFeedBody);
        assertThat(taskPage.path("items").get(0)).isEqualTo(aiComment);
        assertThat(toolResult(connection.token(), "list_activities", Map.of(
                "workspaceId", workspaceId, "entityType", "task", "entityId", taskId, "limit", 1
        ))).isEqualTo(taskPage);

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", workspaceId)
                        .param("entityType", "task")
                        .param("entityId", taskId.toString())
                        .param("cursor", taskPage.path("nextCursor").asText())
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].action").value("task.created"))
                .andExpect(jsonPath("$.hasMore").value(false));

        JsonNode nodeComment = toolResult(connection.token(), "add_progress_comment", Map.of(
                "workspaceId", workspaceId, "taskId", "", "nodeId", nodeId, "body", "- 知识板块小结"
        ));
        assertThat(nodeComment.path("action").asText()).isEqualTo("knowledge_node.commented");
        assertThat(nodeComment.path("summary").path("name").asText()).isEqualTo("Query Planning");
        assertThat(nodeComment.path("actorType").asText()).isEqualTo("ai");

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/comments", workspaceId, nodeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("body", "  **人工补记**  "))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action").value("knowledge_node.commented"))
                .andExpect(jsonPath("$.actorType").value("user"))
                .andExpect(jsonPath("$.source").value("rest"))
                .andExpect(jsonPath("$.aiConnectionId").doesNotExist())
                .andExpect(jsonPath("$.summary.body").value("**人工补记**"));

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/activities", workspaceId)
                        .param("entityId", nodeId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].entityId").value(nodeId.toString()));

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/comments", workspaceId, taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("body", "细化下一步"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action").value("task.commented"))
                .andExpect(jsonPath("$.actorType").value("user"));
    }

    @Test
    void progressCommentsRejectInvalidBodiesAmbiguousTargetsAndInactiveEntities() throws Exception {
        UUID workspaceId = createWorkspace("Comment Validation");
        UUID otherWorkspaceId = createWorkspace("Other Comment Workspace");
        UUID nodeId = createNode(workspaceId, "Comment Target");
        UUID foreignNodeId = createNode(otherWorkspaceId, "Outside Scope");
        JsonNode task = createTask(workspaceId, nodeId, "Commentable Task");
        UUID taskId = UUID.fromString(task.path("id").asText());
        String token = createConnection(
                "Write-only Progress Bot", "chatgpt", List.of(workspaceId), List.of("write")).token();

        for (Map<String, Object> args : List.<Map<String, Object>>of(
                Map.of("workspaceId", workspaceId, "body", "No target"),
                Map.of("workspaceId", workspaceId, "body", "Blank targets", "taskId", "", "nodeId", ""),
                Map.of("workspaceId", workspaceId, "body", "Two targets", "taskId", taskId, "nodeId", nodeId)
        )) {
            JsonNode error = assertToolError(token, "add_progress_comment", args, "BAD_REQUEST");
            assertThat(error.path("message").asText()).isEqualTo("Provide exactly one of taskId or nodeId");
        }

        String longBody = "x".repeat(20_001);
        for (String invalidBody : List.of("  \n", longBody)) {
            mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/comments", workspaceId, taskId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("body", invalidBody))))
                    .andExpect(status().isBadRequest());
            assertToolError(token, "add_progress_comment", Map.of(
                    "workspaceId", workspaceId, "taskId", taskId, "body", invalidBody
            ), "BAD_REQUEST");
        }

        assertToolError(token, "add_progress_comment", Map.of(
                "workspaceId", workspaceId, "nodeId", foreignNodeId, "body", "Cross-workspace target"
        ), "NOT_FOUND");

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/trash", workspaceId, nodeId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());
        assertToolError(token, "add_progress_comment", Map.of(
                "workspaceId", workspaceId, "nodeId", nodeId, "body", "Trashed node"
        ), "NOT_FOUND");
        assertToolError(token, "add_progress_comment", Map.of(
                "workspaceId", workspaceId, "taskId", taskId, "body", "Trashed task"
        ), "NOT_FOUND");
    }

    @Test
    void relationToolsPersistThroughSharedServicesAndRespectPermissions() throws Exception {
        UUID workspaceId = createWorkspace("Learning Relations");
        UUID sourceNode = createNode(workspaceId, "Foundations");
        UUID targetNode = createNode(workspaceId, "Applied");
        UUID blockerTask = UUID.fromString(createTask(workspaceId, sourceNode, "Prerequisite").path("id").asText());
        UUID blockedTask = UUID.fromString(createTask(workspaceId, targetNode, "Apply the concept").path("id").asText());
        String organize = createConnection(
                "Organization Bot", "chatgpt", List.of(workspaceId), List.of("organize")).token();
        String write = createConnection(
                "Resource Bot", "chatgpt", List.of(workspaceId), List.of("write")).token();

        JsonNode updated = toolResult(organize, "update_knowledge_node", Map.of(
                "workspaceId", workspaceId, "nodeId", sourceNode, "version", 0,
                "name", "Core Concepts", "description", "## Notes", "icon", "book", "sort", 2, "isFavorite", true
        ));
        assertThat(updated.path("name").asText()).isEqualTo("Core Concepts");
        assertThat(updated.path("isFavorite").asBoolean()).isTrue();
        assertThat(updated.path("version").asLong()).isEqualTo(1);
        assertToolError(organize, "update_knowledge_node", Map.of(
                "workspaceId", workspaceId, "nodeId", sourceNode, "version", 0, "name", "Stale"
        ), "CONFLICT");

        JsonNode link = toolResult(organize, "create_knowledge_link", Map.of(
                "workspaceId", workspaceId, "sourceNodeId", sourceNode, "targetNodeId", targetNode
        ));
        assertThat(link.path("sourceNodeId").asText()).isEqualTo(sourceNode.toString());
        assertThat(link.path("targetNodeId").asText()).isEqualTo(targetNode.toString());

        JsonNode dependent = toolResult(organize, "add_task_dependency", Map.of(
                "workspaceId", workspaceId, "taskId", blockedTask, "blockerTaskId", blockerTask
        ));
        assertThat(dependent.path("blockedBy").get(0).path("id").asText()).isEqualTo(blockerTask.toString());
        assertToolError(write, "add_task_dependency", Map.of(
                "workspaceId", workspaceId, "taskId", blockerTask, "blockerTaskId", blockedTask
        ), "CONFLICT");

        JsonNode linked = toolResult(write, "link_task_node", Map.of(
                "workspaceId", workspaceId, "taskId", blockedTask, "nodeId", sourceNode
        ));
        assertThat(linked.path("nodeId").asText()).isEqualTo(sourceNode.toString());

        String resourceUrl = "https://example.org/study/notes";
        Map<String, Object> resourceArgs = Map.of(
                "workspaceId", workspaceId, "nodeId", targetNode, "taskId", blockedTask,
                "title", "Study notes", "url", resourceUrl, "resourceType", "note", "sort", 3
        );
        JsonNode denied = objectMapper.readTree(mcpCall(
                organize, toolCallBody("add_external_resource", resourceArgs)
        ).getResponse().getContentAsString());
        assertThat(denied.path("error").path("code").asInt()).isEqualTo(-32003);
        JsonNode resource = toolResult(write, "add_external_resource", resourceArgs);
        assertThat(resource.path("url").asText()).isEqualTo(resourceUrl);
        assertThat(resource.path("resourceType").asText()).isEqualTo("note");
        assertThat(resource.path("sort").asInt()).isEqualTo(3);
        assertToolError(write, "add_external_resource", Map.of(
                "workspaceId", workspaceId, "taskId", blockedTask, "title", "Invalid URL", "url", "file:///study"
        ), "BAD_REQUEST");

        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tasks/{taskId}", workspaceId, blockedTask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedNodes[0].nodeId").value(sourceNode.toString()))
                .andExpect(jsonPath("$.blockedBy[0].id").value(blockerTask.toString()));
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/resources", workspaceId)
                        .param("taskId", blockedTask.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(resource.path("id").asText()));
    }

    @Test
    void publicSkillIsAvailableWithoutIdentityAndMatchesThePackagedFile() throws Exception {
        ACTIVE_USER.set(null);
        MvcResult response = mockMvc.perform(get("/api/v1/mcp/skill.md"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(MediaType.parseMediaType(response.getResponse().getContentType()))
                .isEqualTo(new MediaType("text", "markdown", java.nio.charset.StandardCharsets.UTF_8));
        assertThat(response.getResponse().getContentAsString()).startsWith("---\nname: learning-os\n");
        assertThat(response.getResponse().getContentAsByteArray()).isEqualTo(
                new org.springframework.core.io.ClassPathResource("skills/learning-os/SKILL.md").getContentAsByteArray());
    }

    @Test
    void knowledgeSearchReadsAllTypesAndBatchReturnsFullContentWithPartialMisses() throws Exception {
        UUID ws = createWorkspace("Knowledge search");
        UUID parent = createNode(ws, "系统");
        UUID other = createWorkspace("Other knowledge");
        UUID foreignTask = UUID.fromString(createTask(other, createNode(other, "Other node"), "Private").path("id").asText());
        String token = createConnection("Search writer", "codex", List.of(ws), List.of("read", "write", "organize")).token();
        String node = toolResult(token, "create_knowledge_node", Map.of("workspaceId", ws,
                "parentId", parent, "name", "索引", "description", "锁与并发")).path("id").asText();
        String body = "填充".repeat(150) + " B+ 与 GC " + "更多".repeat(140);
        String task = toolResult(token, "quick_record", Map.of("workspaceId", ws, "nodeId", node,
                "title", "Index study", "markdown", body, "priority", "high",
                "resources", List.of("https://learning.example.com/B+"))).path("id").asText();
        toolResult(token, "record_learning_review", Map.of("workspaceId", ws, "taskId", task, "note", "复述 B+"));
        toolResult(token, "record_learning_review", Map.of("workspaceId", ws, "nodeId", node, "note", "复述持久化"));

        JsonNode single = toolResult(token, "search_knowledge", Map.of("workspaceId", ws, "query", "锁")).path("items");
        assertThat(single).hasSize(1);
        assertThat(single.get(0).path("type").asText()).isEqualTo("node");
        JsonNode titleHit = toolResult(token, "search_knowledge", Map.of("workspaceId", ws, "query", "索引")).path("items");
        assertThat(titleHit).hasSize(1);
        assertThat(titleHit.get(0).path("label").asText()).isEqualTo("索引");
        assertThat(titleHit.get(0).path("snippet").asText()).isEqualTo("锁与并发");
        JsonNode hits = toolResult(token, "search_knowledge", Map.of("workspaceId", ws, "query", "b+",
                "nodeId", parent, "includeSubtree", true)).path("items");
        assertThat(hits).hasSize(3);
        assertThat(hits.findValuesAsText("type")).containsExactlyInAnyOrder("task", "review", "resource");
        assertThat(hits.findValuesAsText("nodePath")).containsOnly("系统 / 索引");
        assertThat(hits.findValuesAsText("snippet")).allSatisfy(snippet -> {
            assertThat(snippet).contains("B+");
            assertThat(snippet.length()).isLessThanOrEqualTo(160);
        });
        assertThat(toolResult(token, "search_knowledge", Map.of("workspaceId", ws, "query", "B+",
                "nodeId", parent, "types", List.of("task"))).path("items")).isEmpty();
        assertToolError(token, "search_knowledge", Map.of("workspaceId", other, "query", "Private"), "NOT_FOUND");

        JsonNode compact = toolResult(token, "search_tasks", Map.of("workspaceId", ws, "query", "gc", "compact", true))
                .path("items").get(0);
        assertThat(compact.has("description")).isFalse();
        assertThat(compact.path("excerpt").asText()).contains("GC").hasSizeLessThanOrEqualTo(160);

        UUID missingNode = UUID.randomUUID();
        JsonNode batch = toolResult(token, "batch_get_knowledge", Map.of("workspaceId", ws,
                "nodeIds", List.of(node, missingNode), "taskIds", List.of(task, foreignTask)));
        assertThat(batch.findValuesAsText("nodePath")).containsExactly("系统 / 索引");
        assertThat(batch.path("nodes").get(0).path("description").asText()).isEqualTo("锁与并发");
        assertThat(batch.path("nodes").get(0).path("stats").path("effectiveTaskCount").asInt()).isEqualTo(1);
        assertThat(batch.path("nodes").get(0).path("reviews")).hasSize(1);
        assertThat(batch.path("tasks").get(0).path("description").asText()).isEqualTo(body);
        assertThat(batch.path("tasks").get(0).path("resources")).hasSize(1);
        assertThat(batch.path("tasks").get(0).path("reviews")).hasSize(1);
        assertThat(batch.path("notFound")).map(JsonNode::asText).containsExactly(missingNode.toString(), foreignTask.toString());
        JsonNode core = toolResult(token, "batch_get_knowledge", Map.of("workspaceId", ws, "taskIds", List.of(task),
                "include", List.of())).path("tasks").get(0);
        assertThat(core.has("reviews")).isFalse();
        assertThat(core.has("description")).isTrue();

        JsonNode outline = toolResult(token, "get_knowledge_tree", Map.of("workspaceId", ws, "compact", true));
        assertThat(outline.path("tree")).hasSize(2);
        assertThat(outline.path("tree").get(0).fieldNames()).toIterable()
                .containsExactlyInAnyOrder("id", "name", "effectiveTaskCount", "doneCount", "defaultColorKey");
        assertThat(outline.has("links")).isFalse();
    }

    @Test
    void quickRecordAndAppendUsePermissionAwareWritesAndOptionalVersions() throws Exception {
        UUID ws = createWorkspace("Knowledge writes");
        UUID node = createNode(ws, "Concurrency");
        String token = createConnection("Writer", "codex", List.of(ws), List.of("read", "write")).token();
        String capture = createConnection("Capture only", "codex", List.of(ws), List.of("capture")).token();
        JsonNode inbox = toolResult(capture, "quick_record", Map.of("workspaceId", ws, "nodeId", node,
                "title", "Inbox idea", "priority", "urgent", "resources", List.of("https://learning.example.com")));
        assertThat(inbox.path("inbox").asBoolean()).isTrue();
        assertThat(inbox.path("resourceCount").asInt()).isOne();
        assertThat(toolResult(token, "get_task_detail", Map.of("workspaceId", ws, "taskId", inbox.path("id").asText()))
                .path("priority").asText()).isEqualTo("urgent");
        assertToolError(capture, "quick_record", Map.of("workspaceId", ws,
                "title", "Invalid resource", "resources", List.of("file:///tmp/invalid")), "BAD_REQUEST");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM tasks WHERE workspace_id = ?", Integer.class, ws))
                .isOne();

        JsonNode recorded = toolResult(token, "quick_record", Map.of("workspaceId", ws, "nodeId", node,
                "title", "Transaction", "markdown", "Initial"));
        String task = recorded.path("id").asText();
        assertThat(recorded.path("nodeId").asText()).isEqualTo(node.toString());
        String done = StreamSupport.stream(toolResult(token, "list_workflow_statuses", Map.of("workspaceId", ws))
                .spliterator(), false).filter(status -> status.path("category").asText().equals("done"))
                .findFirst().orElseThrow().path("id").asText();
        JsonNode append = toolResult(token, "append_content", Map.of("workspaceId", ws, "targetType", "task",
                "targetId", task, "heading", "边界推演", "markdown", "Serialized writes", "statusId", done));
        assertThat(append.fieldNames()).toIterable().containsExactlyInAnyOrder("id", "version", "updatedLength");
        assertThat(append.path("version").asLong()).isEqualTo(1);
        JsonNode nodeAppend = toolResult(token, "append_content", Map.of("workspaceId", ws, "targetType", "knowledge_node",
                "targetId", node, "heading", "Mechanism", "markdown", "Row locking"));
        assertThat(nodeAppend.path("version").asLong()).isEqualTo(1);
        assertThat(toolResult(capture, "append_content", Map.of("workspaceId", ws, "targetType", "task",
                "targetId", task, "markdown", "Progress")).has("commentId")).isTrue();
        JsonNode gracefulCapture = toolResult(capture, "append_content", Map.of("workspaceId", ws, "targetType", "task",
                "targetId", task, "markdown", "Progress with status hint", "statusId", done));
        assertThat(gracefulCapture.has("commentId")).isTrue();
        assertThat(gracefulCapture.path("statusSkipped").asBoolean()).isTrue();
        assertToolError(token, "append_content", Map.of("workspaceId", ws, "targetType", "knowledge_node",
                "targetId", node, "markdown", "Invalid status target", "statusId", done), "BAD_REQUEST");

        String organizer = createConnection("Organizer", "codex", List.of(ws), List.of("read", "write", "organize")).token();
        JsonNode organizedInbox = toolResult(organizer, "organize_task", Map.of("workspaceId", ws,
                "taskId", inbox.path("id").asText(), "nodeId", node));
        assertThat(organizedInbox.path("nodeId").asText()).isEqualTo(node.toString());

        JsonNode updatedTask = toolResult(token, "update_task", Map.of("workspaceId", ws, "taskId", task, "title", "Updated task"));
        assertThat(updatedTask.path("title").asText()).isEqualTo("Updated task");
        assertThat(updatedTask.path("description").asText()).isEqualTo("Initial\n\n### 边界推演\nSerialized writes");
        assertThat(updatedTask.path("statusId").asText()).isEqualTo(done);
        JsonNode updatedNode = toolResult(token, "update_knowledge_node", Map.of("workspaceId", ws, "nodeId", node, "name", "Locks"));
        assertThat(updatedNode.path("name").asText()).isEqualTo("Locks");
        assertThat(updatedNode.path("description").asText()).isEqualTo("### Mechanism\nRow locking");
        assertToolError(token, "update_task", Map.of("workspaceId", ws, "taskId", task, "version", 0, "title", "Stale"), "CONFLICT");
        assertToolError(token, "update_knowledge_node", Map.of("workspaceId", ws, "nodeId", node, "version", 0, "name", "Stale"), "CONFLICT");

        toolResult(organizer, "archive_knowledge_node", Map.of("workspaceId", ws, "nodeId", node, "version", 2));
        assertThat(toolResult(token, "append_content", Map.of("workspaceId", ws, "targetType", "knowledge_node",
                "targetId", node, "markdown", "Historical supplement")).path("version").asLong()).isEqualTo(4);
        toolResult(organizer, "unarchive_knowledge_node", Map.of("workspaceId", ws, "nodeId", node, "version", 4));

        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> toolResult(token, "append_content", Map.of("workspaceId", ws, "targetType", "task",
                    "targetId", task, "markdown", "Concurrent A")));
            var b = executor.submit(() -> toolResult(token, "append_content", Map.of("workspaceId", ws, "targetType", "task",
                    "targetId", task, "markdown", "Concurrent B")));
            assertThat(List.of(a.get().path("version").asLong(), b.get().path("version").asLong()))
                    .containsExactlyInAnyOrder(3L, 4L);
        }
        assertThat(toolResult(token, "get_task_detail", Map.of("workspaceId", ws, "taskId", task))
                .path("description").asText()).contains("Concurrent A", "Concurrent B");
    }

    @Test
    void batchLinkingSkipsExistingEdgesAndRollsBackAnInvalidBatch() throws Exception {
        UUID ws = createWorkspace("Knowledge links");
        UUID source = createNode(ws, "WAL");
        UUID target = createNode(ws, "Raft");
        String task = createTask(ws, source, "Apply Raft").path("id").asText();
        String blocker = createTask(ws, target, "Read the paper").path("id").asText();
        String token = createConnection("Organize", "codex", List.of(ws), List.of("read", "organize")).token();
        Map<String, Object> args = Map.of("workspaceId", ws,
                "nodeLinks", List.of(Map.of("sourceNodeId", source, "targetNodeId", target)),
                "taskNodes", List.of(Map.of("taskId", task, "nodeId", target)),
                "taskDependencies", List.of(Map.of("taskId", task, "blockerTaskId", blocker)));
        JsonNode first = toolResult(token, "link_knowledge", args);
        assertThat(first.path("createdCount").asInt()).isEqualTo(3);
        assertThat(first.path("skippedCount").asInt()).isZero();
        JsonNode repeat = toolResult(token, "link_knowledge", args);
        assertThat(repeat.path("createdCount").asInt()).isZero();
        assertThat(repeat.path("skippedCount").asInt()).isEqualTo(3);

        assertToolError(token, "create_knowledge_link", Map.of("workspaceId", ws,
                "sourceNodeId", source, "targetNodeId", target), "CONFLICT");
        assertToolError(token, "link_knowledge", Map.of("workspaceId", ws,
                "nodeLinks", List.of(Map.of("sourceNodeId", target, "targetNodeId", source)),
                "taskDependencies", List.of(Map.of("taskId", blocker, "blockerTaskId", task))), "CONFLICT");
        JsonNode batch = toolResult(token, "batch_get_knowledge", Map.of("workspaceId", ws,
                "nodeIds", List.of(source, target), "taskIds", List.of(task, blocker)));
        assertThat(batch.path("nodes").get(0).path("outgoingLinks")).hasSize(1);
        assertThat(batch.path("nodes").get(1).path("backlinks")).hasSize(1);
        assertThat(batch.path("nodes").get(1).path("outgoingLinks")).isEmpty();
        assertThat(batch.path("tasks").get(0).path("linkedNodes")).hasSize(1);
        assertThat(batch.path("tasks").get(0).path("blockedBy")).hasSize(1);
        assertThat(batch.path("tasks").get(1).path("blocking")).hasSize(1);
    }

    private String toolCallBody(String tool, Map<String, Object> arguments) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "jsonrpc", "2.0", "id", 1, "method", "tools/call",
                "params", Map.of("name", tool, "arguments", arguments)
        ));
    }

    private JsonNode toolResult(String token, String tool, Map<String, Object> arguments) throws Exception {
        return extractToolResultJson(mcpCall(token, toolCallBody(tool, arguments)));
    }

    private JsonNode assertToolError(String token, String tool, Map<String, Object> arguments, String code) throws Exception {
        MvcResult response = mcpCall(token, toolCallBody(tool, arguments));
        JsonNode result = objectMapper.readTree(response.getResponse().getContentAsString()).path("result");
        assertThat(result.path("isError").asBoolean()).isTrue();
        JsonNode error = objectMapper.readTree(result.path("content").get(0).path("text").asText());
        assertThat(error.path("error").asText()).isEqualTo(code);
        return error;
    }

    private JsonNode createTask(UUID workspaceId, UUID nodeId, String title) throws Exception {
        MvcResult response = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/tasks", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nodeId", nodeId, "title", title))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(response.getResponse().getContentAsString());
    }

    private record CreatedConn(UUID id, String token) {
    }

    private CreatedConn createConnection(String name, String provider, List<UUID> wsIds, List<String> perms) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "name", name, "provider", provider, "workspaceIds", wsIds, "permissions", perms));
        MvcResult res = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode node = objectMapper.readTree(res.getResponse().getContentAsString());
        return new CreatedConn(
                UUID.fromString(node.get("connection").get("id").asText()),
                node.get("plainTextToken").asText()
        );
    }

    private MvcResult mcpCall(String token, String jsonRpcBody) throws Exception {
        return mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRpcBody))
                .andExpect(status().isOk())
                .andReturn();
    }

    private JsonNode extractToolResultJson(MvcResult res) throws Exception {
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode result = root.get("result");
        assertThat(result.get("isError").asBoolean()).isFalse();
        String text = result.get("content").get(0).get("text").asText();
        return objectMapper.readTree(text);
    }

    private UUID createWorkspace(String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID ws, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }
}
