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
import java.util.Optional;
import java.util.UUID;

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

        // tools/list returns ONLY the 5 read tools
        MvcResult listToolsRes = mcpCall(token, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}");
        JsonNode tools = objectMapper.readTree(listToolsRes.getResponse().getContentAsString()).get("result").get("tools");
        List<String> toolNames = new ArrayList<>();
        for (JsonNode t : tools) {
            toolNames.add(t.get("name").asText());
        }
        assertThat(toolNames).containsExactlyInAnyOrder(
                "list_workspaces", "get_knowledge_tree", "get_local_graph", "search_tasks", "get_task_detail");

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
