package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Stage5V1EnhancementsIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UuidV7IdentifierGenerator idGenerator;

    @Test
    void concurrentTaskCreationProducesUniqueIdentifiersStableAcrossMoveAndSubtreeQueryWorks() throws Exception {
        UUID ws = createWorkspace("OS Study", "os");
        UUID root = createNode(ws, null, "Operating Systems", null);
        UUID child = createNode(ws, root, "Virtual Memory", null);
        UUID grandChild = createNode(ws, child, "Page Tables", null);
        UUID otherNode = createNode(ws, null, "Networking", null);

        // Create 10 tasks concurrently under different nodes in the same workspace
        int total = 10;
        ExecutorService pool = Executors.newFixedThreadPool(5);
        List<Callable<JsonNode>> calls = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            final int idx = i;
            UUID targetNode = (idx % 3 == 0) ? root : (idx % 3 == 1 ? child : grandChild);
            calls.add(() -> {
                MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(Map.of(
                                        "nodeId", targetNode,
                                        "title", "Concurrent Task " + idx,
                                        "priority", idx % 2 == 0 ? "high" : "medium"
                                ))))
                        .andExpect(status().isCreated())
                        .andReturn();
                return objectMapper.readTree(res.getResponse().getContentAsString());
            });
        }

        List<Future<JsonNode>> futures = pool.invokeAll(calls);
        pool.shutdown();

        Set<String> identifiers = new HashSet<>();
        Set<Long> taskNumbers = new HashSet<>();
        JsonNode firstTask = null;
        for (Future<JsonNode> f : futures) {
            JsonNode task = f.get();
            if (firstTask == null) {
                firstTask = task;
            }
            identifiers.add(task.get("identifier").asText());
            taskNumbers.add(task.get("taskNumber").asLong());
        }

        assertThat(identifiers).hasSize(total);
        for (long n = 1; n <= total; n++) {
            assertThat(taskNumbers).contains(n);
            assertThat(identifiers).contains("OS-" + n);
        }

        // Move a task via organize -> identifier must remain unchanged
        UUID movedTaskId = UUID.fromString(firstTask.get("id").asText());
        String originalIdentifier = firstTask.get("identifier").asText();
        long originalVersion = firstTask.get("version").asLong();

        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{id}/organize", ws, movedTaskId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", otherNode,
                                "version", originalVersion
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identifier").value(originalIdentifier))
                .andExpect(jsonPath("$.nodeId").value(otherNode.toString()));

        // Direct node query vs includeSubtree=true
        MvcResult directRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks", ws)
                        .param("nodeId", root.toString())
                        .param("includeSubtree", "false"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode directTasks = objectMapper.readTree(directRes.getResponse().getContentAsString());

        MvcResult subtreeRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks", ws)
                        .param("nodeId", root.toString())
                        .param("includeSubtree", "true"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode subtreeTasks = objectMapper.readTree(subtreeRes.getResponse().getContentAsString());

        // 1 of the 10 tasks was moved to otherNode, so 9 remain in root subtree
        assertThat(subtreeTasks.size()).isEqualTo(total - 1);
        assertThat(directTasks.size()).isLessThan(subtreeTasks.size());
    }

    @Test
    void inboxSnoozeHidesFutureSnoozedTasksByDefaultAndRevealsWhenExpiredOrIncluded() throws Exception {
        UUID ws = createWorkspace("Snooze WS", "SNZ");
        Instant future = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        Instant past = Instant.now().minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);

        JsonNode futureTask = captureInbox(ws, "Snoozed Future", future);
        JsonNode expiredTask = captureInbox(ws, "Snoozed Expired", past);
        JsonNode normalTask = captureInbox(ws, "Normal Inbox", null);

        // Default GET /inbox hides future-snoozed task
        MvcResult defaultRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/inbox", ws))
                .andExpect(status().isOk())
                .andReturn();
        List<String> defaultIds = extractIds(defaultRes);
        assertThat(defaultIds)
                .containsExactlyInAnyOrder(expiredTask.get("id").asText(), normalTask.get("id").asText())
                .doesNotContain(futureTask.get("id").asText());

        // includeSnoozed=true returns all 3
        MvcResult allRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/inbox", ws)
                        .param("includeSnoozed", "true"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(extractIds(allRes)).containsExactlyInAnyOrder(
                futureTask.get("id").asText(), expiredTask.get("id").asText(), normalTask.get("id").asText());

        // Clearing snooze via PATCH makes it visible in default inbox
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/tasks/{id}", ws, futureTask.get("id").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "clearSnooze", true,
                                "version", futureTask.get("version").asLong()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snoozedUntil").doesNotExist());

        MvcResult afterClearRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/inbox", ws))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(extractIds(afterClearRes)).contains(futureTask.get("id").asText());
    }

    @Test
    void taskDependenciesComputeIsBlockedAndRejectCycles() throws Exception {
        UUID ws = createWorkspace("Deps WS", "DEP");
        UUID node = createNode(ws, null, "Algorithms", null);
        UUID doneStatusId = findStatusIdByCategory(ws, "done");

        JsonNode taskA = createTask(ws, node, "Task A");
        JsonNode taskB = createTask(ws, node, "Task B");
        JsonNode taskC = createTask(ws, node, "Task C");
        UUID idA = UUID.fromString(taskA.get("id").asText());
        UUID idB = UUID.fromString(taskB.get("id").asText());
        UUID idC = UUID.fromString(taskC.get("id").asText());

        // A blocks B, B blocks C
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/dependencies", ws, idB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("blockerTaskId", idA))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isBlocked").value(true))
                .andExpect(jsonPath("$.blockedBy[0].id").value(idA.toString()));

        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/dependencies", ws, idC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("blockerTaskId", idB))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isBlocked").value(true));

        // C blocks A -> cycle A -> B -> C -> A must return 409 CONFLICT
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/dependencies", ws, idA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("blockerTaskId", idC))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // Self-dependency must return 409 CONFLICT
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/dependencies", ws, idA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("blockerTaskId", idA))))
                .andExpect(status().isConflict());

        // Complete A -> B.isBlocked becomes false
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/tasks/{taskId}", ws, idA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "statusId", doneStatusId,
                                "version", taskA.get("version").asLong()
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{taskId}", ws, idB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBlocked").value(false))
                .andExpect(jsonPath("$.blockedBy[0].id").value(idA.toString()))
                .andExpect(jsonPath("$.blocking[0].id").value(idC.toString()));

        // Delete dependency A -> B
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/tasks/{taskId}/dependencies/{blockerId}", ws, idB, idA))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/workspaces/{ws}/tasks/{taskId}", ws, idB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.blockedBy").isEmpty());
    }

    @Test
    void externalResourcesRejectUnsafeUrlsAndAllowHttps() throws Exception {
        UUID ws = createWorkspace("Resources WS", "RES");
        UUID node = createNode(ws, null, "MIT 6.828", null);

        // Reject javascript:
        mockMvc.perform(post("/api/v1/workspaces/{ws}/resources", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", node,
                                "title", "XSS Attempt",
                                "url", "javascript:alert(1)"
                        ))))
                .andExpect(status().isBadRequest());

        // Reject data:
        mockMvc.perform(post("/api/v1/workspaces/{ws}/resources", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", node,
                                "title", "Data URI",
                                "url", "data:text/html,<h1>evil</h1>"
                        ))))
                .andExpect(status().isBadRequest());

        // Accept https:
        MvcResult createdRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/resources", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", node,
                                "title", "xv6 Book",
                                "url", "https://pdos.csail.mit.edu/6.828/2023/xv6/book-riscv-rev3.pdf",
                                "resourceType", "link"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resourceType").value("link"))
                .andReturn();
        String resourceId = objectMapper.readTree(createdRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources", ws).param("nodeId", node.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(resourceId));

        mockMvc.perform(delete("/api/v1/workspaces/{ws}/resources/{resourceId}", ws, resourceId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources", ws).param("nodeId", node.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void localGraphDepth1And2AndBacklinksAndMcpLocalGraphWork() throws Exception {
        UUID ws = createWorkspace("Graph & Backlinks WS", "GRP");
        UUID root = createNode(ws, null, "RootNode", "See [[SideNode]] for details");
        UUID child = createNode(ws, root, "ChildNode", null);
        UUID grandChild = createNode(ws, child, "GrandChildNode", null);
        UUID sideNode = createNode(ws, null, "SideNode", null);
        UUID farNode = createNode(ws, null, "FarNode", null);

        // knowledge_links: Child <-> SideNode, SideNode <-> FarNode
        mockMvc.perform(post("/api/v1/workspaces/{ws}/links", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("sourceNodeId", child, "targetNodeId", sideNode))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/links", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("sourceNodeId", sideNode, "targetNodeId", farNode))))
                .andExpect(status().isCreated());

        // Task linked via task_knowledge_links to SideNode, and another task mentioning [[SideNode]]
        JsonNode linkedTask = createTask(ws, child, "Linked Task");
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/links", ws, linkedTask.get("id").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("nodeId", sideNode))))
                .andExpect(status().isCreated());

        MvcResult mentionTaskRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", grandChild,
                                "title", "Mention Task",
                                "description", "Relates to [[SideNode]] concepts"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String mentionTaskId = objectMapper.readTree(mentionTaskRes.getResponse().getContentAsString()).get("id").asText();

        // Local graph depth=1 centered on ChildNode: Root, Child, GrandChild, SideNode (excludes FarNode)
        MvcResult depth1Res = mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/local-graph", ws, child)
                        .param("depth", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depth").value(1))
                .andReturn();
        JsonNode depth1 = objectMapper.readTree(depth1Res.getResponse().getContentAsString());
        assertThat(extractField(depth1.get("nodes"), "id")).containsExactlyInAnyOrder(
                root.toString(), child.toString(), grandChild.toString(), sideNode.toString());
        assertThat(depth1.get("hierarchyEdges").size()).isEqualTo(2);
        assertThat(depth1.get("links").size()).isEqualTo(1);

        // Local graph depth=2 centered on ChildNode: includes FarNode too
        MvcResult depth2Res = mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/local-graph", ws, child)
                        .param("depth", "2"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode depth2 = objectMapper.readTree(depth2Res.getResponse().getContentAsString());
        assertThat(extractField(depth2.get("nodes"), "id")).containsExactlyInAnyOrder(
                root.toString(), child.toString(), grandChild.toString(), sideNode.toString(), farNode.toString());
        assertThat(depth2.get("links").size()).isEqualTo(2);

        // depth=3 must return 400
        mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/local-graph", ws, child)
                        .param("depth", "3"))
                .andExpect(status().isBadRequest());

        // Backlinks for SideNode
        MvcResult backlinksRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{nodeId}/backlinks", ws, sideNode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeName").value("SideNode"))
                .andReturn();
        JsonNode backlinks = objectMapper.readTree(backlinksRes.getResponse().getContentAsString());
        assertThat(extractField(backlinks.get("linkedNodes"), "id"))
                .containsExactlyInAnyOrder(child.toString(), farNode.toString());
        assertThat(extractField(backlinks.get("linkedTasks"), "id"))
                .containsExactly(linkedTask.get("id").asText());
        assertThat(extractField(backlinks.get("mentionedByNodes"), "id"))
                .containsExactly(root.toString());
        assertThat(extractField(backlinks.get("mentionedByTasks"), "id"))
                .containsExactly(mentionTaskId);

        // Verify MCP get_local_graph tool works with read-only AI connection
        MvcResult connRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "LocalGraph Reader",
                                "provider", "claude",
                                "workspaceIds", List.of(ws),
                                "permissions", List.of("read")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(connRes.getResponse().getContentAsString()).get("plainTextToken").asText();

        MvcResult mcpRes = mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "jsonrpc", "2.0",
                                "id", 10,
                                "method", "tools/call",
                                "params", Map.of(
                                        "name", "get_local_graph",
                                        "arguments", Map.of("workspaceId", ws, "nodeId", child, "depth", 1)
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isError").value(false))
                .andReturn();
        JsonNode mcpPayload = objectMapper.readTree(
                objectMapper.readTree(mcpRes.getResponse().getContentAsString())
                        .get("result").get("content").get(0).get("text").asText()
        );
        assertThat(mcpPayload.get("nodes").size()).isEqualTo(4);
    }

    @Test
    void templatesSavedViewsNodePinsAndCrossUserIsolationWork() throws Exception {
        UUID ws = createWorkspace("Templates & Views WS", "TPL");
        UUID node = createNode(ws, null, "Systems", null);

        // 1. Default 3 templates seeded automatically on workspace creation
        MvcResult tplListRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/templates", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode templates = objectMapper.readTree(tplListRes.getResponse().getContentAsString());
        assertThat(templates.size()).isEqualTo(3);
        UUID firstTemplateId = UUID.fromString(templates.get(0).get("id").asText());

        // Create task from template -> parent + subtasks created in one transaction
        MvcResult fromTplRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/from-template", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "templateId", firstTemplateId,
                                "nodeId", node,
                                "title", "精读 DDIA 第 5 章"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("精读 DDIA 第 5 章"))
                .andExpect(jsonPath("$.identifier").value("TPL-1"))
                .andReturn();
        JsonNode createdFromTpl = objectMapper.readTree(fromTplRes.getResponse().getContentAsString());
        assertThat(createdFromTpl.get("subtasks").size()).isGreaterThanOrEqualTo(2);

        // 2. Saved Views CRUD
        MvcResult viewRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/views", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "High Priority Board",
                                "icon", "flame",
                                "filterConfig", Map.of("priority", List.of("urgent", "high")),
                                "displayConfig", Map.of("layout", "board", "groupBy", "status")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.displayConfig.layout").value("board"))
                .andExpect(jsonPath("$.filterConfig.priority[0]").value("urgent"))
                .andReturn();
        String viewId = objectMapper.readTree(viewRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(patch("/api/v1/workspaces/{ws}/views/{viewId}", ws, viewId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Urgent List",
                                "displayConfig", Map.of("layout", "list")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Urgent List"))
                .andExpect(jsonPath("$.displayConfig.layout").value("list"));

        mockMvc.perform(get("/api/v1/workspaces/{ws}/views", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(delete("/api/v1/workspaces/{ws}/views/{viewId}", ws, viewId))
                .andExpect(status().isNoContent());

        // 3. Node isFavorite & pinnedX/pinnedY reflected in /graph and clearable via clearPin
        mockMvc.perform(patch("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, node)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "isFavorite", true,
                                "pinnedX", 120.5,
                                "pinnedY", -45.25,
                                "version", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isFavorite").value(true))
                .andExpect(jsonPath("$.pinnedX").value(120.5))
                .andExpect(jsonPath("$.pinnedY").value(-45.25));

        mockMvc.perform(get("/api/v1/workspaces/{ws}/graph", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes[0].isFavorite").value(true))
                .andExpect(jsonPath("$.nodes[0].pinnedX").value(120.5))
                .andExpect(jsonPath("$.nodes[0].pinnedY").value(-45.25));

        mockMvc.perform(patch("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, node)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "clearPin", true,
                                "version", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinnedX").doesNotExist())
                .andExpect(jsonPath("$.pinnedY").doesNotExist());

        // 4. Cross-user isolation -> 404 NOT_FOUND on another user's workspace
        UUID otherUser = idGenerator.generateUuid();
        UUID otherWs = idGenerator.generateUuid();
        UUID otherNode = idGenerator.generateUuid();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (?, ?, ?)",
                otherUser, "other-" + otherUser + "@learningos.local", "Other User"
        );
        jdbcTemplate.update(
                "INSERT INTO workspaces (id, owner_user_id, name, issue_prefix) VALUES (?, ?, 'Foreign WS', 'FOR')",
                otherWs, otherUser
        );
        jdbcTemplate.update(
                "INSERT INTO knowledge_nodes (id, workspace_id, name, sort) VALUES (?, ?, 'Foreign Node', 0)",
                otherNode, otherWs
        );

        mockMvc.perform(get("/api/v1/workspaces/{ws}/views", otherWs)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/templates", otherWs)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/resources", otherWs)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/trash", otherWs)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{n}", otherWs, otherNode)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{n}/local-graph", otherWs, otherNode)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{ws}/nodes/{n}/backlinks", otherWs, otherNode)).andExpect(status().isNotFound());
    }

    @Test
    void workspaceTrashViewAndPermanentNodeDeleteWork() throws Exception {
        UUID ws = createWorkspace("Trash WS", "TRH");
        UUID activeNode = createNode(ws, null, "ActiveNode", null);
        UUID parentNode = createNode(ws, null, "ParentNode", null);
        UUID childNode = createNode(ws, parentNode, "ChildNode", null);

        // Create tasks: main + subtask under ChildNode, standalone task under ActiveNode, and an Inbox task
        JsonNode childTask = createTask(ws, childNode, "Child Task");
        UUID childTaskId = UUID.fromString(childTask.get("id").asText());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentTaskId", childTaskId,
                                "title", "Child Subtask"
                        ))))
                .andExpect(status().isCreated());
        JsonNode activeNodeTask = createTask(ws, activeNode, "Standalone Trashed Task");
        JsonNode inboxTask = captureInbox(ws, "Inbox Trashed Task", null);

        // Attach a knowledge_link and an external_resource to ChildNode to confirm cascade cleanup
        mockMvc.perform(post("/api/v1/workspaces/{ws}/links", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourceNodeId", activeNode,
                                "targetNodeId", childNode
                        ))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/resources", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", childNode,
                                "title", "Ref Doc",
                                "url", "https://example.com/ref"
                        ))))
                .andExpect(status().isCreated());

        // 1. Permanent delete on an active node must fail with 409 CONFLICT
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, parentNode))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // 2. Trash ParentNode subtree, ActiveNode's standalone task, and Inbox task
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{nodeId}/trash", ws, parentNode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/trash", ws, activeNodeTask.get("id").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + activeNodeTask.get("version").asLong() + "}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks/{taskId}/trash", ws, inboxTask.get("id").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + inboxTask.get("version").asLong() + "}"))
                .andExpect(status().isOk());

        // 3. GET /trash returns trashedNodes & trashedTasks with accurate active flags
        MvcResult trashRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/trash", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceId").value(ws.toString()))
                .andReturn();
        JsonNode trash = objectMapper.readTree(trashRes.getResponse().getContentAsString());

        JsonNode trashedNodes = trash.get("trashedNodes");
        assertThat(trashedNodes.size()).isEqualTo(2);
        Map<String, JsonNode> nodeMap = new java.util.HashMap<>();
        for (JsonNode n : trashedNodes) {
            nodeMap.put(n.get("id").asText(), n);
        }
        assertThat(nodeMap.get(parentNode.toString()).get("parentActive").asBoolean()).isTrue();
        assertThat(nodeMap.get(parentNode.toString()).get("parentId").isNull()).isTrue();
        assertThat(nodeMap.get(childNode.toString()).get("parentActive").asBoolean()).isFalse();
        assertThat(nodeMap.get(childNode.toString()).get("parentId").asText()).isEqualTo(parentNode.toString());

        JsonNode trashedTasks = trash.get("trashedTasks");
        assertThat(trashedTasks.size()).isEqualTo(4);
        Map<String, JsonNode> taskMap = new java.util.HashMap<>();
        for (JsonNode t : trashedTasks) {
            taskMap.put(t.get("id").asText(), t);
        }
        JsonNode childTaskItem = taskMap.get(childTaskId.toString());
        assertThat(childTaskItem.get("taskKey").asText()).startsWith("TRH-");
        assertThat(childTaskItem.get("primaryNodeId").asText()).isEqualTo(childNode.toString());
        assertThat(childTaskItem.get("primaryNodeName").asText()).isEqualTo("ChildNode");
        assertThat(childTaskItem.get("primaryNodeActive").asBoolean()).isFalse();

        JsonNode activeNodeTaskItem = taskMap.get(activeNodeTask.get("id").asText());
        assertThat(activeNodeTaskItem.get("primaryNodeId").asText()).isEqualTo(activeNode.toString());
        assertThat(activeNodeTaskItem.get("primaryNodeName").asText()).isEqualTo("ActiveNode");
        assertThat(activeNodeTaskItem.get("primaryNodeActive").asBoolean()).isTrue();

        JsonNode inboxTaskItem = taskMap.get(inboxTask.get("id").asText());
        assertThat(inboxTaskItem.get("primaryNodeId").isNull()).isTrue();
        assertThat(inboxTaskItem.get("primaryNodeName").isNull()).isTrue();
        assertThat(inboxTaskItem.get("primaryNodeActive").asBoolean()).isTrue();

        // 4. Permanently delete ParentNode subtree -> 204 NO CONTENT
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, parentNode))
                .andExpect(status().isNoContent());

        // Second delete returns 404 NOT FOUND
        mockMvc.perform(delete("/api/v1/workspaces/{ws}/nodes/{nodeId}", ws, parentNode))
                .andExpect(status().isNotFound());

        // GET /trash now has 0 trashedNodes and only the 2 unrelated trashedTasks (ActiveNode task + Inbox task)
        MvcResult afterTrashRes = mockMvc.perform(get("/api/v1/workspaces/{ws}/trash", ws))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trashedNodes.length()").value(0))
                .andExpect(jsonPath("$.trashedTasks.length()").value(2))
                .andReturn();
        assertThat(extractField(objectMapper.readTree(afterTrashRes.getResponse().getContentAsString()).get("trashedTasks"), "id"))
                .containsExactlyInAnyOrder(activeNodeTask.get("id").asText(), inboxTask.get("id").asText());
    }

    private UUID createWorkspace(String name, String issuePrefix) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "issuePrefix", issuePrefix
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private UUID createNode(UUID ws, UUID parentId, String name, String description) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("name", name);
        if (parentId != null) {
            body.put("parentId", parentId);
        }
        if (description != null) {
            body.put("description", description);
        }
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private JsonNode createTask(UUID ws, UUID nodeId, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId,
                                "title", title
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode captureInbox(UUID ws, String title, Instant snoozedUntil) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("title", title);
        if (snoozedUntil != null) {
            body.put("snoozedUntil", snoozedUntil.toString());
        }
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/inbox", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private UUID findStatusIdByCategory(UUID ws, String category) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/statuses", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode statuses = objectMapper.readTree(res.getResponse().getContentAsString());
        for (JsonNode s : statuses) {
            if (category.equals(s.get("category").asText())) {
                return UUID.fromString(s.get("id").asText());
            }
        }
        throw new IllegalStateException("Status category not found: " + category);
    }

    private List<String> extractIds(MvcResult res) throws Exception {
        return extractField(objectMapper.readTree(res.getResponse().getContentAsString()), "id");
    }

    private List<String> extractField(JsonNode arrayNode, String field) {
        List<String> values = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            values.add(item.get(field).asText());
        }
        return values;
    }
}
