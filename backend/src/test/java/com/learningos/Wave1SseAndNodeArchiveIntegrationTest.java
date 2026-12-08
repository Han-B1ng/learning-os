package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.event.WorkspaceChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Wave1SseAndNodeArchiveIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void nodeSubtreeArchiveUnarchiveAndGraphStatsInvariantsHold() throws Exception {
        UUID ws = createWorkspace("Wave1 Archive Lab", "w1");
        Map<String, UUID> statusByCategory = fetchStatusMap(ws);

        JsonNode root = createNode(ws, null, "Distributed Systems");
        UUID rootId = UUID.fromString(root.get("id").asText());
        JsonNode child = createNode(ws, rootId, "Consensus");
        UUID childId = UUID.fromString(child.get("id").asText());
        JsonNode grandChild = createNode(ws, childId, "Raft");
        UUID grandChildId = UUID.fromString(grandChild.get("id").asText());

        // Tasks under root, child, and grandChild:
        // - root has 1 todo task
        // - child has 1 done task and 1 in_progress task
        // - grandChild has 1 done task and 1 backlog task
        createTask(ws, rootId, "Root Todo", statusByCategory.get("todo"));
        createTask(ws, childId, "Child Done", statusByCategory.get("done"));
        createTask(ws, childId, "Child Active", statusByCategory.get("in_progress"));
        createTask(ws, grandChildId, "GrandChild Done", statusByCategory.get("done"));
        createTask(ws, grandChildId, "GrandChild Backlog", statusByCategory.get("backlog"));

        // Before archive: root aggregates all 5 tasks (2 done, 1 in_progress, 1 todo, 1 backlog -> blue)
        JsonNode graphBefore = getGraph(ws, false);
        JsonNode rootStatsBefore = findGraphNode(graphBefore, rootId);
        assertThat(rootStatsBefore.get("effectiveTaskCount").asLong()).isEqualTo(5);
        assertThat(rootStatsBefore.get("doneCount").asLong()).isEqualTo(2);
        assertThat(rootStatsBefore.get("inProgressCount").asLong()).isEqualTo(1);
        assertThat(rootStatsBefore.get("defaultColorKey").asText()).isEqualTo("blue");

        // Stale version on archive -> 409 Conflict
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{id}/archive", ws, childId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("version", 99))))
                .andExpect(status().isConflict());

        // Archive child subtree (archives child + grandChild)
        MvcResult archiveRes = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{id}/archive", ws, childId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("version", child.get("version").asLong()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").isNotEmpty())
                .andExpect(jsonPath("$.version").value(child.get("version").asLong() + 1))
                .andReturn();
        JsonNode archivedChild = objectMapper.readTree(archiveRes.getResponse().getContentAsString());

        // Default tree excludes archived child + grandChild
        JsonNode defaultTree = getTree(ws, false);
        assertThat(defaultTree).hasSize(1);
        assertThat(defaultTree.get(0).get("id").asText()).isEqualTo(rootId.toString());
        assertThat(defaultTree.get(0).get("children")).isEmpty();

        // includeArchived=true returns full tree with archivedAt populated on child & grandChild
        JsonNode fullTree = getTree(ws, true);
        assertThat(fullTree).hasSize(1);
        JsonNode treeChild = fullTree.get(0).get("children").get(0);
        assertThat(treeChild.get("id").asText()).isEqualTo(childId.toString());
        assertThat(treeChild.get("archivedAt").isNull()).isFalse();
        JsonNode treeGrandChild = treeChild.get("children").get(0);
        assertThat(treeGrandChild.get("id").asText()).isEqualTo(grandChildId.toString());
        assertThat(treeGrandChild.get("archivedAt").isNull()).isFalse();
        long archivedGrandChildVersion = treeGrandChild.get("version").asLong();

        // Graph invariant check (includeArchived=false):
        // - Only root is returned in graph.nodes
        // - Root retains 2 done tasks from archived child/grandChild + 1 todo task on root itself = 3 effective, 2 done, 0 in_progress -> purple!
        JsonNode graphAfterArchive = getGraph(ws, false);
        assertThat(graphAfterArchive.get("nodes")).hasSize(1);
        JsonNode rootStatsAfter = findGraphNode(graphAfterArchive, rootId);
        assertThat(rootStatsAfter.get("effectiveTaskCount").asLong()).isEqualTo(3);
        assertThat(rootStatsAfter.get("doneCount").asLong()).isEqualTo(2);
        assertThat(rootStatsAfter.get("inProgressCount").asLong()).isEqualTo(0);
        assertThat(rootStatsAfter.get("backlogCount").asLong()).isEqualTo(0);
        assertThat(rootStatsAfter.get("todoCount").asLong()).isEqualTo(1);
        assertThat(rootStatsAfter.get("defaultColorKey").asText()).isEqualTo("purple");

        // includeArchived=true graph includes all 3 nodes
        JsonNode graphWithArchived = getGraph(ws, true);
        assertThat(graphWithArchived.get("nodes")).hasSize(3);
        JsonNode childStatsArchived = findGraphNode(graphWithArchived, childId);
        assertThat(childStatsArchived.get("archivedAt").isNull()).isFalse();
        assertThat(childStatsArchived.get("effectiveTaskCount").asLong()).isEqualTo(2);
        assertThat(childStatsArchived.get("doneCount").asLong()).isEqualTo(2);

        // Creating a child node under an archived node is rejected (409)
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "parentId", childId,
                                "name", "Should Fail"
                        ))))
                .andExpect(status().isConflict());

        // Creating a task under an archived node is rejected (404 via requireActiveNodeInWorkspace)
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", childId,
                                "title", "Task Under Archived Node"
                        ))))
                .andExpect(status().isNotFound());

        // Unarchiving grandChild while parent child is still archived -> 409 Conflict
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{id}/unarchive", ws, grandChildId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("version", archivedGrandChildVersion))))
                .andExpect(status().isConflict());

        // Unarchive child subtree -> restores both child and grandChild
        mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes/{id}/unarchive", ws, childId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("version", archivedChild.get("version").asLong()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedAt").isEmpty());

        // Default tree & graph are back to full 3 nodes and 5 effective tasks on root
        JsonNode graphRestored = getGraph(ws, false);
        assertThat(graphRestored.get("nodes")).hasSize(3);
        JsonNode rootStatsRestored = findGraphNode(graphRestored, rootId);
        assertThat(rootStatsRestored.get("effectiveTaskCount").asLong()).isEqualTo(5);
        assertThat(rootStatsRestored.get("doneCount").asLong()).isEqualTo(2);
        assertThat(rootStatsRestored.get("inProgressCount").asLong()).isEqualTo(1);
        assertThat(rootStatsRestored.get("defaultColorKey").asText()).isEqualTo("blue");
    }

    @Test
    void mcpArchiveAndUnarchiveKnowledgeNodeToolsWork() throws Exception {
        UUID ws = createWorkspace("MCP Archive WS", "mcpa");
        JsonNode node = createNode(ws, null, "Compilers");
        UUID nodeId = UUID.fromString(node.get("id").asText());
        long version = node.get("version").asLong();

        // Create AI connection with read + organize permissions
        MvcResult connRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Archive Agent",
                                "provider", "claude",
                                "workspaceIds", List.of(ws),
                                "permissions", List.of("read", "organize")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String token = objectMapper.readTree(connRes.getResponse().getContentAsString()).get("plainTextToken").asText();

        // Call archive_knowledge_node via MCP
        JsonNode archivePayload = callMcpTool(token, "archive_knowledge_node", Map.of(
                "workspaceId", ws.toString(),
                "nodeId", nodeId.toString(),
                "version", version
        ));
        assertThat(archivePayload.get("archivedAt").isNull()).isFalse();
        long archivedVersion = archivePayload.get("version").asLong();

        // get_knowledge_tree without includeArchived -> empty tree
        JsonNode treeHidden = callMcpTool(token, "get_knowledge_tree", Map.of("workspaceId", ws.toString()));
        assertThat(treeHidden.get("tree")).isEmpty();

        // get_knowledge_tree with includeArchived=true -> returns archived node
        JsonNode treeShown = callMcpTool(token, "get_knowledge_tree", Map.of(
                "workspaceId", ws.toString(),
                "includeArchived", true
        ));
        assertThat(treeShown.get("tree")).hasSize(1);
        assertThat(treeShown.get("tree").get(0).get("archivedAt").isNull()).isFalse();

        // Call unarchive_knowledge_node via MCP
        JsonNode unarchivePayload = callMcpTool(token, "unarchive_knowledge_node", Map.of(
                "workspaceId", ws.toString(),
                "nodeId", nodeId.toString(),
                "version", archivedVersion
        ));
        assertThat(unarchivePayload.get("archivedAt").isNull()).isTrue();
    }

    @Test
    void sseEndpointRejectsAiTokensAndBroadcastsAfterCommitOnly() throws Exception {
        UUID ws = createWorkspace("SSE Realtime WS", "sse");

        // AI tokens must be rejected on /api/v1/.../events
        mockMvc.perform(get("/api/v1/workspaces/{ws}/events", ws)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer los_mcp_fake_token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/workspaces/{ws}/events", ws)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer los_ai_fake_token"))
                .andExpect(status().isUnauthorized());

        // Valid owner subscription opens async SSE stream
        MvcResult sseResult = mockMvc.perform(get("/api/v1/workspaces/{ws}/events", ws)
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(sseResult.getResponse().getStatus()).isEqualTo(200);

        // Verify AFTER_COMMIT semantics: rolled-back transaction must NOT broadcast, committed transaction MUST broadcast
        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                    ws, "task", UUID.randomUUID(), "task.rolled_back"));
            status.setRollbackOnly();
        });

        // Trigger a real committed REST write (creates a saved view -> publishes WorkspaceChangedEvent)
        mockMvc.perform(post("/api/v1/workspaces/{ws}/views", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Urgent View",
                                "filterConfig", Map.of("priority", "urgent"),
                                "displayConfig", Map.of()
                        ))))
                .andExpect(status().isCreated());

        // Inspect async response body emitted to the MockMvc SSE stream
        String sseBody = sseResult.getResponse().getContentAsString();
        assertThat(sseBody).contains("event:connected");
        assertThat(sseBody).doesNotContain("task.rolled_back");
        assertThat(sseBody).contains("event:workspace_changed");
        assertThat(sseBody).contains("saved_view.created");
    }

    private UUID createWorkspace(String name, String prefix) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "issuePrefix", prefix))))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
    }

    private JsonNode createNode(UUID ws, UUID parentId, String name) throws Exception {
        Map<String, Object> body = parentId == null
                ? Map.of("name", name)
                : Map.of("parentId", parentId.toString(), "name", name);
        MvcResult res = mockMvc.perform(post("/api/v1/workspaces/{ws}/nodes", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private void createTask(UUID ws, UUID nodeId, String title, UUID statusId) throws Exception {
        mockMvc.perform(post("/api/v1/workspaces/{ws}/tasks", ws)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nodeId", nodeId.toString(),
                                "title", title,
                                "statusId", statusId.toString()
                        ))))
                .andExpect(status().isCreated());
    }

    private Map<String, UUID> fetchStatusMap(UUID ws) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/statuses", ws))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arr = objectMapper.readTree(res.getResponse().getContentAsString());
        Map<String, UUID> map = new java.util.HashMap<>();
        for (JsonNode s : arr) {
            map.put(s.get("category").asText(), UUID.fromString(s.get("id").asText()));
        }
        return map;
    }

    private JsonNode getTree(UUID ws, boolean includeArchived) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/tree", ws)
                        .param("includeArchived", String.valueOf(includeArchived)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode getGraph(UUID ws, boolean includeArchived) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/workspaces/{ws}/graph", ws)
                        .param("includeArchived", String.valueOf(includeArchived)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private JsonNode findGraphNode(JsonNode graph, UUID nodeId) {
        for (JsonNode n : graph.get("nodes")) {
            if (n.get("id").asText().equals(nodeId.toString())) {
                return n;
            }
        }
        throw new AssertionError("Node not found in graph: " + nodeId);
    }

    private JsonNode callMcpTool(String token, String toolName, Map<String, Object> arguments) throws Exception {
        MvcResult res = mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "jsonrpc", "2.0",
                                "id", 1,
                                "method", "tools/call",
                                "params", Map.of("name", toolName, "arguments", arguments)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode envelope = objectMapper.readTree(res.getResponse().getContentAsString());
        assertThat(envelope.path("result").path("isError").asBoolean()).isFalse();
        String text = envelope.path("result").path("content").get(0).path("text").asText();
        return objectMapper.readTree(text);
    }
}
