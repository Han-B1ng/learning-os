package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000097",
        "learningos.owner-auth.email=collaboration-owner@learningos.local",
        "learningos.owner-auth.display-name=Collaboration Owner"
})
class TeamWorkspaceCollaborationIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    @Test
    void teamRolesAndMcpGrantsFollowCurrentMembership() throws Exception {
        String owner = send(HttpMethod.POST, "/api/v1/auth/login", null,
                Map.of("email", "collaboration-owner@learningos.local", "password", "learningos-test-pass"), 200)
                .path("accessToken").asText();
        Account member = register(owner, "collaboration-member");
        Account viewer = register(owner, "collaboration-viewer");

        String teams = "/api/v1/teams";
        JsonNode team = send(HttpMethod.POST, teams, owner, Map.of("name", "协作学习"), 201);
        assertThat(team.path("myRole").asText()).isEqualTo("owner");
        String teamId = team.path("id").asText();
        String members = teams + "/" + teamId + "/members";
        String ownerId = send(HttpMethod.GET, members, owner, null, 200).get(0).path("userId").asText();
        for (Account account : List.of(member, viewer)) {
            send(HttpMethod.POST, members, owner, Map.of("email", account.email().toUpperCase(java.util.Locale.ROOT),
                    "role", account == member ? "member" : "viewer"), 201);
        }
        assertThat(send(HttpMethod.GET, teams, member.token(), null, 200).get(0).path("memberCount").asInt())
                .isEqualTo(3);
        send(HttpMethod.POST, members, member.token(), Map.of("email", viewer.email(), "role", "admin"), 403);
        send(HttpMethod.DELETE, members + "/" + ownerId, owner, null, 409);
        send(HttpMethod.PATCH, members + "/" + ownerId, owner, Map.of("role", "admin"), 409);

        String groups = "/api/v1/workspace-groups";
        String groupId = send(HttpMethod.POST, groups, owner, Map.of("name", "课程", "teamId", teamId), 201)
                .path("id").asText();
        String personalGroup = send(HttpMethod.POST, groups, owner, Map.of("name", "私人分组"), 201).path("id").asText();
        assertThat(send(HttpMethod.GET, groups, viewer.token(), null, 200).get(0).path("id").asText()).isEqualTo(groupId);
        String spaces = "/api/v1/workspaces";
        send(HttpMethod.POST, spaces, owner, Map.of("name", "Invalid", "teamId", teamId, "groupId", personalGroup), 404);
        JsonNode space = send(HttpMethod.POST, spaces, owner,
                Map.of("name", "Systems", "teamId", teamId, "groupId", groupId), 201);
        String spaceId = space.path("id").asText();
        String workspace = spaces + "/" + spaceId;
        assertThat(space.path("groupName").asText()).isEqualTo("课程");
        assertThat(space.path("teamName").asText()).isEqualTo("协作学习");
        assertThat(send(HttpMethod.GET, workspace + "/members", viewer.token(), null, 200).size()).isEqualTo(3);
        assertThat(send(HttpMethod.GET, teams, viewer.token(), null, 200).get(0).path("workspaceCount").asInt())
                .isEqualTo(1);
        send(HttpMethod.PATCH, workspace, member.token(), Map.of("version", 0, "name", "No permission"), 403);

        JsonNode personal = send(HttpMethod.POST, spaces, owner,
                Map.of("name", "Personal to share", "groupId", personalGroup), 201);
        String personalPath = spaces + "/" + personal.path("id").asText();
        send(HttpMethod.GET, personalPath + "/tree", viewer.token(), null, 404);
        JsonNode moved = send(HttpMethod.PATCH, personalPath, owner,
                Map.of("version", personal.path("version").asLong(), "teamId", teamId, "groupId", groupId), 200);
        assertThat(moved.path("teamId").asText()).isEqualTo(teamId);
        assertThat(moved.path("groupId").asText()).isEqualTo(groupId);
        send(HttpMethod.GET, personalPath + "/tree", viewer.token(), null, 200);

        String node = send(HttpMethod.POST, workspace + "/nodes", member.token(), Map.of("name", "Interrupts"), 201)
                .path("id").asText();
        String search = workspace + "/graph/search?q=Interrupts";
        String export = workspace + "/export.zip";
        for (Account account : List.of(member, viewer)) {
            assertThat(send(HttpMethod.GET, search, account.token(), null, 200).findValuesAsText("id"))
                    .containsExactly(node);
            mvc.perform(request(HttpMethod.GET, export)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + account.token())
                            .accept("application/zip"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("application/zip"));
        }
        send(HttpMethod.POST, workspace + "/tasks", member.token(),
                Map.of("nodeId", node, "title", "Invalid assignment", "assigneeUserId", "00000000-0000-0000-0000-000000000001"), 400);
        JsonNode task = send(HttpMethod.POST, workspace + "/tasks", member.token(),
                Map.of("nodeId", node, "title", "Read interrupt docs", "assigneeUserId", viewer.id()), 201);
        String taskId = task.path("id").asText();
        assertThat(task.path("assigneeDisplayName").asText()).isEqualTo("collaboration-viewer");
        String taskPath = workspace + "/tasks/" + taskId;
        assertThat(send(HttpMethod.GET, taskPath, viewer.token(), null, 200).path("assigneeUserId").asText())
                .isEqualTo(viewer.id());
        assertThat(send(HttpMethod.GET, workspace + "/tasks?assigneeUserId=" + viewer.id(), viewer.token(), null, 200)
                .get(0).path("id").asText()).isEqualTo(taskId);
        assertThat(send(HttpMethod.GET, workspace + "/tasks?assigneeUserId=" + member.id(), viewer.token(), null, 200))
                .isEmpty();

        for (String path : List.of("/tree", "/graph", "/tasks", "/statuses", "/trash")) {
            send(HttpMethod.GET, workspace + path, viewer.token(), null, 200);
        }
        JsonNode review = send(HttpMethod.POST, workspace + "/reviews", member.token(),
                Map.of("taskId", taskId, "note", "Summarized interrupt handling"), 201);
        assertThat(review.path("reviewerUserId").asText()).isEqualTo(member.id());
        assertThat(send(HttpMethod.GET, workspace + "/reviews", viewer.token(), null, 200)
                .get(0).path("reviewerDisplayName").asText()).isEqualTo("collaboration-member");
        send(HttpMethod.POST, workspace + "/nodes", viewer.token(), Map.of("name", "Forbidden"), 403);
        send(HttpMethod.PATCH, taskPath, viewer.token(), Map.of("version", task.path("version").asLong(),
                "clearAssignee", true), 403);

        String viewerMcp = mcpToken(viewer, spaceId);
        String memberMcp = mcpToken(member, spaceId);
        Map<String, Object> write = Map.of("workspaceId", spaceId, "nodeId", node, "title", "MCP assignment",
                "assigneeUserId", member.id());
        assertThat(tool(viewerMcp, "create_task", write).path("error").asText()).isEqualTo("FORBIDDEN");
        JsonNode mcpTask = tool(memberMcp, "create_task", write);
        assertThat(mcpTask.path("assigneeUserId").asText()).isEqualTo(member.id());
        JsonNode cleared = tool(memberMcp, "update_task", Map.of("workspaceId", spaceId, "taskId",
                mcpTask.path("id").asText(), "clearAssignee", true));
        assertThat(cleared.path("assigneeUserId").isNull()).isTrue();
        assertThat(tool(memberMcp, "search_tasks", Map.of("workspaceId", spaceId, "assigneeUserId", viewer.id()))
                .path("count").asInt()).isEqualTo(1);

        send(HttpMethod.PATCH, members + "/" + member.id(), owner, Map.of("role", "viewer"), 200);
        assertThat(tool(memberMcp, "create_task", write).path("error").asText()).isEqualTo("FORBIDDEN");
        send(HttpMethod.GET, workspace + "/tree", member.token(), null, 200);
        send(HttpMethod.DELETE, members + "/" + member.id(), owner, null, 204);
        send(HttpMethod.GET, workspace + "/tree", member.token(), null, 404);
        send(HttpMethod.GET, search, member.token(), null, 404);
        mvc.perform(request(HttpMethod.GET, export)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + member.token())
                        .accept("application/zip"))
                .andExpect(status().isNotFound());
        assertThat(tool(memberMcp, "create_task", write).path("error").asText()).isEqualTo("NOT_FOUND");
        assertThat(tool(memberMcp, "search_tasks", Map.of("workspaceId", spaceId)).path("error").asText())
                .isEqualTo("NOT_FOUND");
        JsonNode memberSpaces = send(HttpMethod.GET, spaces, member.token(), null, 200);
        assertThat(memberSpaces.size()).isEqualTo(1);
        assertThat(memberSpaces.get(0).path("teamId").isNull()).isTrue();
        assertThat(memberSpaces.get(0).path("myRole").asText()).isEqualTo("owner");

        send(HttpMethod.DELETE, groups + "/" + groupId, owner, null, 204);
        JsonNode ownerSpaces = send(HttpMethod.GET, spaces, owner, null, 200);
        assertThat(ownerSpaces.findValuesAsText("id")).contains(spaceId);
        assertThat(ownerSpaces.findValues("groupId")).allMatch(JsonNode::isNull);
        send(HttpMethod.DELETE, members + "/" + viewer.id(), viewer.token(), null, 204);
        assertThat(send(HttpMethod.GET, taskPath, owner, null, 200).path("assigneeUserId").isNull()).isTrue();
    }

    private Account register(String owner, String name) throws Exception {
        String invite = send(HttpMethod.POST, "/api/v1/admin/invites", owner,
                Map.of("note", name, "maxUses", 1, "expiresInHours", 24), 201).path("code").asText();
        String email = name + "@learningos.local";
        JsonNode auth = send(HttpMethod.POST, "/api/v1/auth/register", null,
                Map.of("email", email, "displayName", name, "password", "Collaboration-Test-Pass1!", "inviteCode", invite), 201);
        return new Account(email, auth.at("/session/user/id").asText(), auth.path("accessToken").asText());
    }

    private String mcpToken(Account account, String workspaceId) throws Exception {
        String token = send(HttpMethod.POST, "/api/v1/ai-connections", account.token(),
                Map.of("name", "Team MCP", "provider", "chatgpt", "workspaceIds", List.of(workspaceId),
                        "permissions", List.of("read", "write")), 201).path("plainTextToken").asText();
        assertThat(token).startsWith("los_mcp_");
        return token;
    }

    private JsonNode tool(String token, String name, Map<String, Object> arguments) throws Exception {
        JsonNode response = send(HttpMethod.POST, "/mcp", token,
                Map.of("jsonrpc", "2.0", "method", "tools/call", "id", 1,
                        "params", Map.of("name", name, "arguments", arguments)), 200);
        return json.readTree(response.at("/result/content/0/text").asText());
    }

    private JsonNode send(HttpMethod method, String path, String token, Object payload, int expected) throws Exception {
        var request = request(method, path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        if (payload != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(payload));
        }
        return json.readTree(mvc.perform(request).andExpect(status().is(expected)).andReturn()
                .getResponse().getContentAsByteArray());
    }

    private record Account(String email, String id, String token) {}
}
