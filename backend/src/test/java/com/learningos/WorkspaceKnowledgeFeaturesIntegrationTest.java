package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import org.hamcrest.Matchers;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WorkspaceKnowledgeFeaturesIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final String WORKSPACE = "/api/v1/workspaces/{workspaceId}";
    private static final String SEARCH = WORKSPACE + "/graph/search";
    private static final String EXPORT = WORKSPACE + "/export.zip";
    private static final CurrentUser OWNER = user("owner");
    private static final ThreadLocal<CurrentUser> USER = ThreadLocal.withInitial(() -> OWNER);

    @TestConfiguration
    static class IdentityConfig {
        @Bean
        @Primary
        CurrentUserProvider exportTestUserProvider() {
            return () -> Optional.ofNullable(USER.get());
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired WorkflowStatusApi workflow;

    @AfterEach
    void resetUser() {
        USER.remove();
    }

    @Test
    void searchesLiteralSingleCharactersAndSymbolsAcrossAllTypesAndScopes() throws Exception {
        UUID ws = workspace("搜索空间");
        UUID root = id(create(WORKSPACE + "/nodes", Map.of("name", "数据库"), ws));
        UUID node = id(create(WORKSPACE + "/nodes", Map.of("name", "索引", "parentId", root, "description", "节点笔记 锁"), ws));
        UUID task = id(create(WORKSPACE + "/tasks", Map.of("title", "存储原理", "description", "B+ 与锁的 Markdown", "nodeId", node), ws));
        UUID review = id(create(WORKSPACE + "/reviews", Map.of("taskId", task, "outcome", "solid", "note", "复述锁"), ws));
        UUID resource = id(create(WORKSPACE + "/resources", Map.of("nodeId", node, "title", "锁资料", "url", "https://example.org/b+"), ws));
        create(WORKSPACE + "/inbox", Map.of("title", "GC", "description", "收件箱笔记"), ws);

        mvc.perform(get(SEARCH, ws).param("q", "锁"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(Matchers.containsInAnyOrder(
                        node.toString(), task.toString(), review.toString(), resource.toString())))
                .andExpect(jsonPath("$[?(@.type == 'review')].taskId").value(Matchers.contains(task.toString())))
                .andExpect(jsonPath("$[?(@.type == 'resource')].url").value(Matchers.contains("https://example.org/b+")));

        mvc.perform(get(SEARCH, ws).param("q", "B+").param("types", "task,review")
                        .param("nodeId", root.toString()).param("includeSubtree", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(task.toString()))
                .andExpect(jsonPath("$[0].nodePath").value("数据库 / 索引"))
                .andExpect(jsonPath("$[0].snippet").value("B+ 与锁的 Markdown"));
        mvc.perform(get(SEARCH, ws).param("q", "B+").param("nodeId", root.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(SEARCH, ws).param("q", "GC"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].nodePath").value("Inbox"))
                .andExpect(jsonPath("$[0].snippet").value("GC"));
        mvc.perform(get(SEARCH, ws)).andExpect(status().isBadRequest());
        mvc.perform(get(SEARCH, ws).param("q", " ")).andExpect(status().isBadRequest());
        mvc.perform(get(SEARCH, ws).param("q", "锁").param("limit", "51")).andExpect(status().isBadRequest());
        mvc.perform(get(SEARCH, ws).param("q", "锁").param("types", "folder")).andExpect(status().isBadRequest());

        USER.set(user("search-outsider"));
        mvc.perform(get(SEARCH, ws).param("q", "锁")).andExpect(status().isNotFound());
    }

    @Test
    void exportsUtf8TreeWithCollisionSafeNamesAndCompleteMarkdown() throws Exception {
        UUID ws = workspace("学习归档");
        UUID root = id(create(WORKSPACE + "/nodes", Map.of("name", "知识/树"), ws));
        UUID child = id(create(WORKSPACE + "/nodes",
                Map.of("name", "数据\\库:*?", "parentId", root, "description", "**知识正文**"), ws));
        create(WORKSPACE + "/nodes", Map.of("name", "数据/库?", "parentId", root), ws);
        create(WORKSPACE + "/links", Map.of("sourceNodeId", root, "targetNodeId", child), ws);

        JsonNode task = create(WORKSPACE + "/tasks",
                Map.of("nodeId", child, "title", "事务:/锁?", "description", "## 任务正文\n\n全量笔记"), ws);
        UUID taskId = id(task);
        UUID done = workflow.listByWorkspaceId(ws).stream().filter(s -> s.category().equals("done"))
                .findFirst().map(WorkflowStatusView::id).orElseThrow();
        JsonNode subtask = create(WORKSPACE + "/tasks",
                Map.of("parentTaskId", taskId, "title", "已完成子任务", "statusId", done), ws);
        JsonNode blocker = create(WORKSPACE + "/inbox", Map.of("title", "捕获/清单", "description", "收件箱正文"), ws);
        create(WORKSPACE + "/tasks/" + taskId + "/dependencies", Map.of("blockerTaskId", id(blocker)), ws);

        create(WORKSPACE + "/reviews", Map.of("taskId", taskId, "outcome", "fuzzy", "note", "第一段复述\n\n完整笔记"), ws);
        create(WORKSPACE + "/reviews", Map.of("taskId", taskId, "outcome", "solid", "note", "第二段复述"), ws);
        create(WORKSPACE + "/reviews", Map.of("nodeId", child, "outcome", "revisit", "note", "节点复述"), ws);
        create(WORKSPACE + "/resources", Map.of("taskId", taskId, "title", "任务资料", "url", "https://example.org/task"), ws);
        create(WORKSPACE + "/resources", Map.of("nodeId", child, "title", "节点资料", "url", "https://example.org/node"), ws);
        create(WORKSPACE + "/cycles", Map.of("name", "周期一", "startDate", "2026-12-01", "endDate", "2026-12-20"), ws);
        create(WORKSPACE + "/milestones", Map.of("name", "里程碑一"), ws);

        Map<String, String> files = archive(ws);
        assertThat(files).containsKeys("README.md", "nodes/知识-树/_index.md", "nodes/知识-树/数据-库/_index.md",
                "nodes/知识-树/数据-库-2/_index.md");
        assertThat(files.get("README.md")).contains("学习归档", "ZIP", "UTC", "Nodes: 3", "Tasks: 3", "周期一", "里程碑一");
        assertThat(files.get("nodes/知识-树/_index.md")).contains("Outgoing Links", "<数据-库/_index.md>");
        assertThat(files.get("nodes/知识-树/数据-库/_index.md")).contains("archived: false", "**知识正文**", "Backlinks",
                "<../_index.md>", "https://example.org/node", "revisit", "节点复述");
        String taskMd = files.get("nodes/知识-树/数据-库/" + task.get("identifier").asText() + "-事务-锁.md");
        assertThat(taskMd).contains("identifier:", "status:", "dueDate: null", "## 任务正文\n\n全量笔记",
                "- [x] " + subtask.get("identifier").asText(), "Blocked By",
                "捕获/清单", "https://example.org/task")
                .containsSubsequence("fuzzy", "第一段复述\n\n完整笔记", "solid", "第二段复述");
        assertThat(files.get("inbox/" + blocker.get("identifier").asText() + "-捕获-清单.md")).contains("收件箱正文");
    }

    @Test
    void exportsAnEmptyWorkspaceAndRejectsOtherUsers() throws Exception {
        UUID ws = workspace("空空间");
        assertThat(archive(ws)).containsOnlyKeys("README.md");
        USER.set(user("export-outsider"));
        mvc.perform(get(EXPORT, ws).accept("application/zip")).andExpect(status().isNotFound());
        USER.set(null);
        mvc.perform(get(EXPORT, ws).accept("application/zip")).andExpect(status().isUnauthorized());
    }

    private Map<String, String> archive(UUID workspaceId) throws Exception {
        var response = mvc.perform(get(EXPORT, workspaceId).accept("application/zip"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/zip"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"zip-export.zip\""))
                .andReturn().getResponse();
        Map<String, String> files = new LinkedHashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()), StandardCharsets.UTF_8)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                assertThat(files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8))).isNull();
            }
        }
        return files;
    }

    private UUID workspace(String name) throws Exception {
        return id(create("/api/v1/workspaces", Map.of("name", name, "issuePrefix", "ZIP")));
    }

    private JsonNode create(String path, Map<String, ?> value, Object... args) throws Exception {
        var response = mvc.perform(post(path, args).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(value))).andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    private static UUID id(JsonNode row) {
        return UUID.fromString(row.get("id").asText());
    }

    private static CurrentUser user(String name) {
        return new CurrentUser(UUID.randomUUID(), name + "@example.org", name);
    }
}
