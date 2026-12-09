package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.integration.service.NotionApiClient;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Wave3ScopedWorkflowsAndNotionIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private NotionApiClient notionApiClient;

    private HttpServer mockNotionServer;

    @AfterEach
    void tearDownNotionServer() {
        notionApiClient.overrideBaseUrlForTest(NotionApiClient.DEFAULT_BASE_URL);
        if (mockNotionServer != null) {
            mockNotionServer.stop(0);
            mockNotionServer = null;
        }
    }

    @Test
    void threeLevelWorkflowAndTemplateInheritanceMigrationAndGraphInvariantsHold() throws Exception {
        UUID ws = createWorkspace("Wave3 Scoped Workflows", "w3w");
        UUID rootId = createNode(ws, null, "AI Systems");
        UUID midId = createNode(ws, rootId, "LLM Inference");
        UUID leafId = createNode(ws, midId, "KV Cache");
        UUID siblingId = createNode(ws, null, "Rust Core");

        // 1. Default effective workflow resolves to workspace default
        mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/effective-workflow", ws, leafId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDirectOverride").value(false))
                .andExpect(jsonPath("$.effectiveScopeNodeId").isEmpty())
                .andExpect(jsonPath("$.statuses.length()").value(6));

        // Create tasks under root, mid, leaf (including one archived and one trashed task under mid)
        UUID midActiveTask = createTask(ws, midId, "Benchmark PagedAttention", null);
        UUID midArchivedTask = createTask(ws, midId, "Archived Inference Note", null);
        UUID midTrashedTask = createTask(ws, midId, "Trashed Scratch Task", null);
        UUID leafTask = createTask(ws, leafId, "Implement Ring Buffer", null);

        // Move midActiveTask to in_progress so graph color becomes blue
        Map<String, UUID> wsDefaultStatuses = fetchDefaultStatusMap(ws);
        updateTaskStatus(ws, midActiveTask, wsDefaultStatuses.get("in_progress"), 0);
        // Archive midArchivedTask and trash midTrashedTask
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{id}/archive", ws, midArchivedTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{id}/trash", ws, midTrashedTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());

        // 2. Enable custom 6-category workflow override on Root
        List<Map<String, Object>> rootCustomStatuses = List.of(
                Map.of("name", "Paper Pool", "color", "#94a3b8", "category", "backlog", "sort", 0, "isDefault", true),
                Map.of("name", "Queued Read", "color", "#64748b", "category", "todo", "sort", 1, "isDefault", false),
                Map.of("name", "Deep Reading", "color", "#2563eb", "category", "in_progress", "sort", 2, "isDefault", false),
                Map.of("name", "Feynman Check", "color", "#eab308", "category", "review", "sort", 3, "isDefault", false),
                Map.of("name", "Mastered", "color", "#16a34a", "category", "done", "sort", 4, "isDefault", false),
                Map.of("name", "Dropped", "color", "#dc2626", "category", "canceled", "sort", 5, "isDefault", false)
        );
        MvcResult rootOverrideRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{nodeId}/workflow-override", ws, rootId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("statuses", rootCustomStatuses))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hasDirectOverride").value(true))
                .andExpect(jsonPath("$.effectiveScopeNodeId").value(rootId.toString()))
                .andExpect(jsonPath("$.statuses.length()").value(6))
                .andReturn();
        Map<String, UUID> rootStatusByCategory = parseStatusesByCategory(rootOverrideRes);

        // Verify Mid and Leaf inherit Root's workflow
        mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/effective-workflow", ws, midId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDirectOverride").value(false))
                .andExpect(jsonPath("$.effectiveScopeNodeId").value(rootId.toString()))
                .andExpect(jsonPath("$.effectiveScopeNodeName").value("AI Systems"));

        // Verify midActiveTask was migrated to Root's in_progress ("Deep Reading")
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, midActiveTask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(rootStatusByCategory.get("in_progress").toString()));

        // Verify PATCH /workflow-statuses/{statusId} renames & recolors without touching category
        UUID rootInProgressId = rootStatusByCategory.get("in_progress");
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/workflow-statuses/{statusId}", ws, rootInProgressId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Active Study", "color", "#1d4ed8"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Active Study"))
                .andExpect(jsonPath("$.color").value("#1d4ed8"))
                .andExpect(jsonPath("$.category").value("in_progress"));

        // Verify default GET /workflow-statuses returns 6 workspace defaults, while includeAllScopes=true returns 12
        mockMvc.perform(get("/api/v1/workspaces/{ws}/workflow-statuses", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));
        mockMvc.perform(get("/api/v1/workspaces/{ws}/workflow-statuses", ws)
                        .param("includeAllScopes", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12));

        // Verify Graph five-color stats remain blue for Root and Mid!
        JsonNode graph = getGraph(ws);
        assertThat(findGraphNode(graph, rootId).get("defaultColorKey").asText()).isEqualTo("blue");
        assertThat(findGraphNode(graph, midId).get("defaultColorKey").asText()).isEqualTo("blue");

        // 3. Enable a second override on Leaf (cloning inherited Root statuses)
        MvcResult leafOverrideRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{nodeId}/workflow-override", ws, leafId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hasDirectOverride").value(true))
                .andExpect(jsonPath("$.effectiveScopeNodeId").value(leafId.toString()))
                .andReturn();
        Map<String, UUID> leafStatusByCategory = parseStatusesByCategory(leafOverrideRes);

        // Leaf task was migrated to Leaf's todo status; create a subtask under leafTask
        UUID leafSubtask = createSubtask(ws, leafId, leafTask, "Profile memory bandwidth");
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, leafTask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(leafStatusByCategory.get("todo").toString()));
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, leafSubtask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(leafStatusByCategory.get("todo").toString()));

        // 4. Move leafTask (with subtask) to siblingId (which uses workspace default workflow) -> auto-aligns status by category!
        JsonNode leafTaskBeforeMove = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, leafTask))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        long leafTaskVersion = leafTaskBeforeMove.get("version").asLong();

        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{id}/organize", ws, leafTask)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", siblingId,
                                "version", leafTaskVersion
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(siblingId.toString()))
                .andExpect(jsonPath("$.statusId").value(wsDefaultStatuses.get("todo").toString()));

        // Subtask also aligned to workspace default todo!
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, leafSubtask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(siblingId.toString()))
                .andExpect(jsonPath("$.statusId").value(wsDefaultStatuses.get("todo").toString()));

        // 5. Preview migration for removing Root's override (must count active + archived + trashed tasks in Root & Mid, excluding Leaf)
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{nodeId}/workflow-migration-preview", ws, rootId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceScopeNodeId").value(rootId.toString()))
                .andExpect(jsonPath("$.targetScopeNodeId").isEmpty())
                .andExpect(jsonPath("$.affectedTaskCount").value(3));

        // 6. Remove Root's override -> succeeds cleanly even with archived & trashed tasks, no FK violation!
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{nodeId}/workflow-override", ws, rootId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDirectOverride").value(false))
                .andExpect(jsonPath("$.effectiveScopeNodeId").isEmpty());

        // midActiveTask migrated back to workspace default in_progress -> graph color stays blue!
        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{id}", ws, midActiveTask))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusId").value(wsDefaultStatuses.get("in_progress").toString()));
        assertThat(findGraphNode(getGraph(ws), midId).get("defaultColorKey").asText()).isEqualTo("blue");

        // 7. Task template nearest-ancestor inheritance: Leaf -> Root -> Global
        createTemplate(ws, rootId, "Root Paper Template");
        createTemplate(ws, leafId, "Leaf Kernel Template");
        createTemplate(ws, siblingId, "Sibling Unrelated Template");

        MvcResult leafTemplatesRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/task-templates", ws)
                        .param("nodeId", leafId.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode leafTemplates = objectMapper.readTree(leafTemplatesRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        List<String> names = new ArrayList<>();
        leafTemplates.forEach(item -> names.add(item.get("name").asText()));
        assertThat(names).contains("Leaf Kernel Template", "Root Paper Template");
        assertThat(names).doesNotContain("Sibling Unrelated Template");
        assertThat(names.indexOf("Leaf Kernel Template")).isLessThan(names.indexOf("Root Paper Template"));
        // Global seeded templates come after node-scoped templates
        assertThat(names.indexOf("Root Paper Template")).isLessThan(names.indexOf("精读资料"));

        // 8. Trash and permanently delete Leaf (which still has its own scoped workflow_statuses!) -> no FK violation
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{nodeId}/trash", ws, leafId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, leafId))
                .andExpect(status().isNoContent());
    }

    @Test
    void notionIntegrationEncryptionSearchPreviewSsrfArchiveAndMcpToolsWorkEndToEnd() throws Exception {
        AtomicReference<String> lastArchiveRequestBody = new AtomicReference<>();
        String fakePageId = "12345678-1234-1234-1234-1234567890ab";
        String fakeParentId = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
        String fakeCreatedPageId = "99999999-8888-7777-6666-555555555555";
        String fakeCreatedPageUrl = "https://www.notion.so/Archived-Task-99999999888877776666555555555555";

        mockNotionServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockNotionServer.createContext("/users/me", exchange -> writeJson(exchange, 200, """
                {"object":"user","name":"Learning OS Bot","bot":{"workspace_name":"Personal Knowledge Hub"}}
                """));
        mockNotionServer.createContext("/search", exchange -> writeJson(exchange, 200, """
                {
                  "results": [
                    {
                      "id": "%s",
                      "url": "https://www.notion.so/Attention-Is-All-You-Need-123456781234123412341234567890ab",
                      "last_edited_time": "2026-12-08T10:00:00.000Z",
                      "properties": {
                        "title": {
                          "type": "title",
                          "title": [{"plain_text": "Attention Is All You Need"}]
                        }
                      }
                    }
                  ]
                }
                """.formatted(fakePageId)));
        mockNotionServer.createContext("/pages/" + fakePageId, exchange -> writeJson(exchange, 200, """
                {
                  "id": "%s",
                  "url": "https://www.notion.so/Attention-Is-All-You-Need-123456781234123412341234567890ab",
                  "properties": {
                    "title": {
                      "type": "title",
                      "title": [{"plain_text": "Attention Is All You Need"}]
                    }
                  }
                }
                """.formatted(fakePageId)));
        mockNotionServer.createContext("/blocks/" + fakePageId + "/children", exchange -> writeJson(exchange, 200, """
                {
                  "has_more": false,
                  "results": [
                    {"type": "heading_1", "heading_1": {"rich_text": [{"plain_text": "Key Ideas"}]}},
                    {"type": "bulleted_list_item", "bulleted_list_item": {"rich_text": [{"plain_text": "Scaled dot-product attention"}]}},
                    {"type": "paragraph", "paragraph": {"rich_text": [{"plain_text": "Multi-head projections improve expressivity."}]}}
                  ]
                }
                """));
        mockNotionServer.createContext("/pages", exchange -> {
            if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                lastArchiveRequestBody.set(body);
                writeJson(exchange, 200, """
                        {"id": "%s", "url": "%s"}
                        """.formatted(fakeCreatedPageId, fakeCreatedPageUrl));
            } else {
                writeJson(exchange, 404, "{\"message\":\"Not found\"}");
            }
        });
        mockNotionServer.start();
        int port = mockNotionServer.getAddress().getPort();
        notionApiClient.overrideBaseUrlForTest("http://127.0.0.1:" + port);

        UUID ws = createWorkspace("Wave3 Notion Lab", "w3n");
        UUID nodeId = createNode(ws, null, "Transformers");
        UUID taskId = createTask(ws, nodeId, "Summarize Self-Attention", null);

        // Add a comment and a learning review to the task
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/comments", ws, taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("body", "Verified softmax scaling by sqrt(d_k)"))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/reviews", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "taskId", taskId,
                                "outcome", "solid",
                                "note", "Can derive QKV attention from scratch"
                        ))))
                .andExpect(status().isCreated());

        // 1. Initial status: disconnected, encryptionAvailable=true
        mockMvc.perform(get("/api/v1/workspaces/{ws}/integrations/notion", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.encryptionAvailable").value(true))
                .andExpect(jsonPath("$.connected").value(false));

        // 2. Connect Notion with plaintext token -> verify encrypted at rest and masked in response/audit
        String secretToken = "ntn_super_secret_demo_token_9876";
        MvcResult connectRes = mockMvc.perform(put("/api/v1/workspaces/{ws}/integrations/notion", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", secretToken,
                                "defaultParentPageId", fakeParentId,
                                "verifyConnection", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.maskedHint").value("ntn_••••9876"))
                .andExpect(jsonPath("$.externalWorkspaceName").value("Personal Knowledge Hub"))
                .andExpect(jsonPath("$.defaultParentPageId").value(fakeParentId))
                .andReturn();
        assertThat(connectRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).doesNotContain(secretToken);

        String storedCiphertext = jdbcTemplate.queryForObject(
                "SELECT encrypted_credentials FROM workspace_integrations WHERE workspace_id = ? AND provider = 'notion'",
                String.class,
                ws
        );
        assertThat(storedCiphertext).startsWith("v1:");
        assertThat(storedCiphertext).doesNotContain(secretToken);

        // Verify activity_logs never leaked plaintext token
        List<String> summaries = jdbcTemplate.queryForList(
                "SELECT summary::text FROM activity_logs WHERE workspace_id = ?",
                String.class,
                ws
        );
        for (String summaryText : summaries) {
            assertThat(summaryText).doesNotContain(secretToken);
        }

        // 3. Search Notion pages
        mockMvc.perform(post("/api/v1/workspaces/{ws}/integrations/notion/search", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("query", "Attention", "pageSize", 10))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].pageId").value(fakePageId))
                .andExpect(jsonPath("$[0].title").value("Attention Is All You Need"));

        // 4. Attach a Notion resource and preview its Markdown outline
        UUID notionResourceId = createResource(
                ws, nodeId, null, "Attention Paper",
                "https://www.notion.so/Attention-Is-All-You-Need-123456781234123412341234567890ab"
        );
        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources/{resId}/notion-preview", ws, notionResourceId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageId").value(fakePageId))
                .andExpect(jsonPath("$.title").value("Attention Is All You Need"))
                .andExpect(jsonPath("$.truncated").value(false))
                .andExpect(jsonPath("$.markdownSummary").value(org.hamcrest.Matchers.containsString("# Key Ideas")))
                .andExpect(jsonPath("$.markdownSummary").value(org.hamcrest.Matchers.containsString("- Scaled dot-product attention")));

        // 5. SSRF protection: non-Notion URL rejected with 400
        UUID nonNotionResourceId = createResource(
                ws, nodeId, null, "Evil Link",
                "https://evil.example.com/123456781234123412341234567890ab"
        );
        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources/{resId}/notion-preview", ws, nonNotionResourceId))
                .andExpect(status().isBadRequest());

        // 6. Archive task to Notion -> creates page and attaches external_resources (resourceType = 'note')
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/archive-to-notion", ws, taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").value(taskId.toString()))
                .andExpect(jsonPath("$.pageId").value(fakeCreatedPageId))
                .andExpect(jsonPath("$.pageUrl").value(fakeCreatedPageUrl))
                .andExpect(jsonPath("$.createdResourceId").isNotEmpty());

        assertThat(lastArchiveRequestBody.get())
                .contains("Summarize Self-Attention")
                .contains("Verified softmax scaling")
                .contains("Can derive QKV attention from scratch");

        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources", ws).param("taskId", taskId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].url").value(fakeCreatedPageUrl))
                .andExpect(jsonPath("$[0].resourceType").value("note"));

        // 7. MCP tools: get_effective_node_workflow (read) & archive_task_to_notion (write)
        String aiToken = createAiConnectionToken(ws, List.of("read", "write"));
        MvcResult mcpWorkflowRes = callMcpTool(aiToken, "get_effective_node_workflow", Map.of(
                "workspaceId", ws.toString(),
                "nodeId", nodeId.toString()
        ));
        JsonNode mcpWorkflowPayload = extractMcpToolPayload(mcpWorkflowRes);
        assertThat(mcpWorkflowPayload.path("workflow").path("statuses").size()).isEqualTo(6);
        assertThat(mcpWorkflowPayload.path("templates").size()).isGreaterThanOrEqualTo(3);

        MvcResult mcpArchiveRes = callMcpTool(aiToken, "archive_task_to_notion", Map.of(
                "workspaceId", ws.toString(),
                "taskId", taskId.toString()
        ));
        JsonNode mcpArchivePayload = extractMcpToolPayload(mcpArchiveRes);
        assertThat(mcpArchivePayload.path("pageId").asText()).isEqualTo(fakeCreatedPageId);

        // 8. Disconnect Notion
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/integrations/notion", ws))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/integrations/notion", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connected").value(false));
    }

    private void writeJson(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private UUID createWorkspace(String name, String prefix) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "issuePrefix", prefix))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID ws, UUID parentId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        if (parentId != null) {
            body.put("parentId", parentId);
        }
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createTask(UUID ws, UUID nodeId, String title, UUID statusId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("nodeId", nodeId);
        body.put("title", title);
        if (statusId != null) {
            body.put("statusId", statusId);
        }
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createSubtask(UUID ws, UUID nodeId, UUID parentTaskId, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId,
                                "parentTaskId", parentTaskId,
                                "title", title
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private void updateTaskStatus(UUID ws, UUID taskId, UUID statusId, long version) throws Exception {
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/tasks/{id}", ws, taskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "statusId", statusId,
                                "version", version
                        ))))
                .andExpect(status().isOk());
    }

    private void createTemplate(UUID ws, UUID nodeId, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        if (nodeId != null) {
            body.put("nodeId", nodeId);
        }
        mockMvc.perform(post("/api/v1/workspaces/{ws}/task-templates", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated());
    }

    private UUID createResource(UUID ws, UUID nodeId, UUID taskId, String title, String url) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("url", url);
        if (nodeId != null) body.put("nodeId", nodeId);
        if (taskId != null) body.put("taskId", taskId);
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/resources", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private Map<String, UUID> fetchDefaultStatusMap(UUID ws) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/workflow-statuses", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arr = objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        Map<String, UUID> map = new LinkedHashMap<>();
        for (JsonNode s : arr) {
            map.put(s.get("category").asText(), UUID.fromString(s.get("id").asText()));
        }
        return map;
    }

    private Map<String, UUID> parseStatusesByCategory(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        Map<String, UUID> map = new LinkedHashMap<>();
        for (JsonNode s : root.path("statuses")) {
            map.put(s.get("category").asText(), UUID.fromString(s.get("id").asText()));
        }
        return map;
    }

    private JsonNode getGraph(UUID ws) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/graph", ws))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode findGraphNode(JsonNode graph, UUID nodeId) {
        for (JsonNode n : graph.path("nodes")) {
            if (nodeId.toString().equals(n.path("id").asText())) {
                return n;
            }
        }
        throw new AssertionError("Node not found in graph: " + nodeId);
    }

    private String createAiConnectionToken(UUID ws, List<String> permissions) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Wave3 MCP Agent",
                                "provider", "claude",
                                "permissions", permissions,
                                "workspaceIds", List.of(ws)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("plainTextToken").asText();
    }

    private MvcResult callMcpTool(String token, String toolName, Map<String, Object> arguments) throws Exception {
        Map<String, Object> rpc = Map.of(
                "jsonrpc", "2.0",
                "id", 1,
                "method", "tools/call",
                "params", Map.of("name", toolName, "arguments", arguments)
        );
        return mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rpc)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private JsonNode extractMcpToolPayload(MvcResult res) throws Exception {
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(root.path("result").path("isError").asBoolean(false)).isFalse();
        String text = root.path("result").path("content").get(0).path("text").asText();
        return objectMapper.readTree(text);
    }
}
