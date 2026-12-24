package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000095",
        "learningos.owner-auth.email=import-owner@learningos.local",
        "learningos.owner-auth.display-name=Import Owner"
})
class WorkspaceMarkdownImportIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private WorkflowStatusApi workflowStatusApi;

    @Test
    void previewsImportsReusesFoldersAndEnforcesSecurityAndRbac() throws Exception {
        String ownerToken = loginOwner();
        Account member = register(ownerToken, "import-member");
        Account viewer = register(ownerToken, "import-viewer");
        Account outsider = register(ownerToken, "import-outsider");

        // Create team + workspace so we can test OWNER, MEMBER, VIEWER, and outsider RBAC
        String teamId = send(HttpMethod.POST, "/api/v1/teams", ownerToken, Map.of("name", "Import Team"), 201)
                .path("id").asText();
        send(HttpMethod.POST, "/api/v1/teams/" + teamId + "/members", ownerToken,
                Map.of("email", member.email(), "role", "member"), 201);
        send(HttpMethod.POST, "/api/v1/teams/" + teamId + "/members", ownerToken,
                Map.of("email", viewer.email(), "role", "viewer"), 201);

        String workspaceId = send(HttpMethod.POST, "/api/v1/workspaces", ownerToken,
                Map.of("name", "Obsidian Vault Space", "teamId", teamId), 201)
                .path("id").asText();
        String importUrl = "/api/v1/workspaces/" + workspaceId + "/import/markdown";

        // Build a realistic Obsidian vault .zip with root wrapper, nested folders, Chinese names,
        // frontmatter, malformed YAML, empty .md, wikilinks, broken wikilinks, and OS/Obsidian junk
        Map<String, byte[]> vaultEntries = new LinkedHashMap<>();
        vaultEntries.put("MyVault/__MACOSX/._Raft.md", "appledouble".getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/.DS_Store", new byte[]{0, 1, 2});
        vaultEntries.put("MyVault/.obsidian/workspace.json", "{}".getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/Distributed/diagram.png", new byte[]{(byte) 0x89, 'P', 'N', 'G'});
        vaultEntries.put("MyVault/Distributed/README.md",
                "Distributed systems overview linking to [[数据库|DB]] and [[MissingNode]].".getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/Distributed/Consensus/Raft.md", """
                ---
                title: "Raft Leader Election"
                priority: high
                status: in_progress
                dueDate: 2026-12-31
                tags: [distributed, consensus]
                ---

                Study Raft heartbeats and relate to [[数据库]] and [[NonExistentTarget]].
                """.getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/Distributed/Malformed.md", """
                ---
                title: Broken Frontmatter Without Closing Fence
                priority: invalid_value
                Body text should still be preserved!
                """.getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/数据库/索引.md", "".getBytes(StandardCharsets.UTF_8));
        vaultEntries.put("MyVault/QuickCapture.md", "Root inbox note mentioning [[Distributed]].".getBytes(StandardCharsets.UTF_8));

        byte[] vaultZip = buildZip(vaultEntries);

        // 1. RBAC: VIEWER gets 403 on preview and import; outsider gets 404
        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                        .param("preview", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.token()))
                .andExpect(status().isForbidden());

        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewer.token()))
                .andExpect(status().isForbidden());

        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                        .param("preview", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsider.token()))
                .andExpect(status().isNotFound());

        // 2. Zip Slip security invariant -> 400
        byte[] maliciousZip = buildZip(Map.of("../escape.md", "evil".getBytes(StandardCharsets.UTF_8)));
        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "evil.zip", "application/zip", maliciousZip))
                        .param("preview", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + member.token()))
                .andExpect(status().isBadRequest());

        // 3. Dry-run preview (MEMBER succeeds -> 200, ZERO database writes)
        JsonNode previewRes = json.readTree(
                mvc.perform(multipart(importUrl)
                                .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                                .param("preview", "true")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + member.token()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.preview").value(true))
                        .andExpect(jsonPath("$.nodesToCreate").value(3)) // Distributed, Consensus, 数据库 (MyVault stripped!)
                        .andExpect(jsonPath("$.nodesCreated").value(0))
                        .andExpect(jsonPath("$.nodesReused").value(0))
                        .andExpect(jsonPath("$.tasksToCreate").value(4)) // Raft, Malformed, 索引, QuickCapture
                        .andExpect(jsonPath("$.tasksCreated").value(0))
                        .andExpect(jsonPath("$.linksToCreate").value(3)) // Distributed->数据库, Raft->数据库, QuickCapture->Distributed
                        .andExpect(jsonPath("$.linksCreated").value(0))
                        .andReturn().getResponse().getContentAsString()
        );
        assertThat(previewRes.path("skippedFiles").size()).isEqualTo(4);
        assertThat(previewRes.path("items").size()).isGreaterThanOrEqualTo(7);

        // Verify ZERO writes occurred during preview
        assertThat(send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/tree", member.token(), null, 200).size())
                .isZero();
        assertThat(send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/tasks", member.token(), null, 200).size())
                .isZero();
        assertThat(send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/inbox", member.token(), null, 200).size())
                .isZero();

        // 4. Execute full import (MEMBER -> 200)
        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + member.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preview").value(false))
                .andExpect(jsonPath("$.nodesCreated").value(3))
                .andExpect(jsonPath("$.nodesReused").value(0))
                .andExpect(jsonPath("$.tasksCreated").value(4))
                .andExpect(jsonPath("$.linksCreated").value(3));

        // Verify tree structure (MyVault stripped -> Distributed & 数据库 at root, Consensus under Distributed)
        JsonNode tree = send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/tree", member.token(), null, 200);
        assertThat(tree.size()).isEqualTo(2);

        JsonNode distributedNode = findNodeByName(tree, "Distributed");
        JsonNode dbNode = findNodeByName(tree, "数据库");
        assertThat(distributedNode).isNotNull();
        assertThat(dbNode).isNotNull();
        assertThat(distributedNode.path("description").asText()).contains("Distributed systems overview");
        assertThat(distributedNode.path("children").size()).isEqualTo(1);
        assertThat(distributedNode.path("children").get(0).path("name").asText()).isEqualTo("Consensus");

        // Verify node-to-node link (Distributed -> 数据库)
        JsonNode distLinks = send(HttpMethod.GET,
                "/api/v1/workspaces/" + workspaceId + "/nodes/" + distributedNode.path("id").asText() + "/links",
                member.token(), null, 200);
        assertThat(distLinks.size()).isEqualTo(1);
        assertThat(distLinks.get(0).path("targetNodeId").asText()).isEqualTo(dbNode.path("id").asText());

        // Verify tasks (frontmatter applied, malformed YAML tolerated, empty file tolerated)
        JsonNode tasks = send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/tasks", member.token(), null, 200);
        assertThat(tasks.size()).isEqualTo(3); // Raft, Malformed, 索引 (assigned to nodes)
        JsonNode raftTask = findByField(tasks, "title", "Raft Leader Election");
        assertThat(raftTask).isNotNull();
        assertThat(raftTask.path("priority").asText()).isEqualTo("high");
        assertThat(raftTask.path("dueDate").asText()).isEqualTo("2026-12-31");
        UUID inProgressStatusId = workflowStatusApi.listByWorkspaceId(UUID.fromString(workspaceId)).stream()
                .filter(s -> "in_progress".equals(s.category()))
                .map(WorkflowStatusView::id)
                .findFirst()
                .orElseThrow();
        assertThat(raftTask.path("statusId").asText()).isEqualTo(inProgressStatusId.toString());

        // Verify Raft task-to-node wikilink (-> 数据库)
        JsonNode raftDetail = send(HttpMethod.GET,
                "/api/v1/workspaces/" + workspaceId + "/tasks/" + raftTask.path("id").asText(),
                member.token(), null, 200);
        assertThat(raftDetail.path("linkedNodes").size()).isEqualTo(1);
        assertThat(raftDetail.path("linkedNodes").get(0).path("nodeId").asText()).isEqualTo(dbNode.path("id").asText());

        JsonNode malformedTask = findByField(tasks, "title", "Malformed");
        assertThat(malformedTask).isNotNull();
        assertThat(malformedTask.path("description").asText()).contains("Body text should still be preserved!");

        JsonNode emptyTask = findByField(tasks, "title", "索引");
        assertThat(emptyTask).isNotNull();

        // Verify root-level QuickCapture went to Inbox and linked to Distributed
        JsonNode inbox = send(HttpMethod.GET, "/api/v1/workspaces/" + workspaceId + "/inbox", member.token(), null, 200);
        assertThat(inbox.size()).isEqualTo(1);
        assertThat(inbox.get(0).path("title").asText()).isEqualTo("QuickCapture");

        // 5. Re-import same zip -> reuses all 3 folders (nodesCreated == 0, nodesReused == 3)
        mvc.perform(multipart(importUrl)
                        .file(new MockMultipartFile("file", "MyVault.zip", "application/zip", vaultZip))
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + member.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodesCreated").value(0))
                .andExpect(jsonPath("$.nodesReused").value(3))
                .andExpect(jsonPath("$.tasksCreated").value(4))
                .andExpect(jsonPath("$.linksCreated").value(2)); // Existing node-to-node link skipped idempotently

        // 6. Multi-file .md upload via `files` part
        MockMultipartFile md1 = new MockMultipartFile(
                "files", "Networking/TCP.md", "text/markdown",
                "---\ntitle: TCP Congestion Control\npriority: medium\n---\nLinks to [[Distributed]].".getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile md2 = new MockMultipartFile(
                "files", "Networking/index.md", "text/markdown",
                "Networking fundamentals.".getBytes(StandardCharsets.UTF_8)
        );
        mvc.perform(multipart(importUrl)
                        .file(md1)
                        .file(md2)
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodesCreated").value(1))
                .andExpect(jsonPath("$.tasksCreated").value(1))
                .andExpect(jsonPath("$.linksCreated").value(1));
    }

    private static byte[] buildZip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue());
                zos.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static JsonNode findNodeByName(JsonNode array, String name) {
        for (JsonNode node : array) {
            if (name.equals(node.path("name").asText())) {
                return node;
            }
        }
        return null;
    }

    private static JsonNode findByField(JsonNode array, String field, String value) {
        for (JsonNode item : array) {
            if (value.equals(item.path(field).asText())) {
                return item;
            }
        }
        return null;
    }

    private String loginOwner() throws Exception {
        return send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", "import-owner@learningos.local", "password", "learningos-test-pass"), 200)
                .path("accessToken").asText();
    }

    private Account register(String adminToken, String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@learningos.local";
        String inviteCode = send(HttpMethod.POST, "/api/v1/admin/invites", adminToken,
                Map.of("maxUses", 1), 201).path("code").asText();
        String token = send(HttpMethod.POST, "/api/v1/auth/register", null,
                Map.of("email", email, "password", "MemberPass123!", "displayName", prefix, "inviteCode", inviteCode), 201)
                .path("accessToken").asText();
        return new Account(email.toLowerCase(Locale.ROOT), token);
    }

    private JsonNode send(HttpMethod method, String path, String token, Object body, int expectedStatus) throws Exception {
        var req = request(method, path).accept(MediaType.APPLICATION_JSON);
        if (token != null) {
            req.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        String raw = mvc.perform(req)
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return raw.isBlank() ? json.createObjectNode() : json.readTree(raw);
    }

    private record Account(String email, String token) {
    }
}
