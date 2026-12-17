package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.auth.jwt-secret=bootstrap-public-api-integration-test-secret-32+",
        "learningos.auth.bootstrap-admin-password=bootstrap-admin-secret-pass",
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000088",
        "learningos.owner-auth.email=bootstrap-admin@learningos.local",
        "learningos.owner-auth.display-name=Bootstrap Admin",
        "learningos.cors.allowed-origins=https://learning.example"
})
class BootstrapAndPublicApiIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final String ORIGIN = "https://learning.example";
    private static final String ADMIN_EMAIL = "bootstrap-admin@learningos.local";
    private static final String ADMIN_PASS = "bootstrap-admin-secret-pass";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void publicOpenApiAndBootstrapEndpointsWorkForGuestsAndAuthenticatedUsers() throws Exception {
        // 1. Public OpenAPI JSON is accessible without authentication in prod profile and supports ETag/304
        MvcResult openApiResult = mockMvc.perform(get("/api/v1/openapi.json"))
                .andExpect(status().isOk())
                .andReturn();
        String etag = openApiResult.getResponse().getHeader(HttpHeaders.ETAG);
        assertThat(etag).isNotBlank();
        mockMvc.perform(get("/api/v1/openapi.json").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());
        JsonNode openApi = objectMapper.readTree(openApiResult.getResponse().getContentAsString());
        assertThat(openApi.path("openapi").asText()).startsWith("3.");
        assertThat(openApi.path("paths").has("/api/v1/auth/login")).isTrue();
        assertThat(openApi.path("paths").has("/api/v1/auth/register")).isTrue();
        assertThat(openApi.path("paths").has("/api/v1/bootstrap")).isTrue();
        assertThat(openApi.path("paths").has("/mcp")).isTrue();

        // 2. Unauthenticated bootstrap returns empty payload without 401
        mockMvc.perform(get("/api/v1/bootstrap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(false))
                .andExpect(jsonPath("$.session.authRequired").value(true))
                .andExpect(jsonPath("$.workspaces").isEmpty())
                .andExpect(jsonPath("$.activeWorkspaceId").isEmpty())
                .andExpect(jsonPath("$.bootstrapData").isEmpty());

        // 3. Login as bootstrap admin
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"" + ADMIN_PASS + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();

        // 4. Create two workspaces and seed a node, assigned task, inbox task, and learning cycle in the second one
        String ws1Id = createWorkspace(accessToken, "Space One", "ONE");
        String ws2Id = createWorkspace(accessToken, "Space Two", "TWO");

        MvcResult nodeResult = mockMvc.perform(post("/api/v1/workspaces/{id}/nodes", ws2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Distributed Systems\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String nodeId = objectMapper.readTree(nodeResult.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/v1/workspaces/{id}/tasks", ws2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Implement Raft leader election\",\"nodeId\":\"" + nodeId + "\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/workspaces/{id}/inbox", ws2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Read Raft paper\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/workspaces/{id}/cycles", ws2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"W50 Consensus Sprint\",\"startDate\":\"2026-12-14\",\"endDate\":\"2026-12-20\",\"status\":\"active\"}"))
                .andExpect(status().isCreated());

        // 5. Authenticated parallel bootstrap with requested workspaceId selects ws2 and returns tree/inbox/views/statuses/tasks/cycles
        MvcResult bootstrapWs2 = mockMvc.perform(get("/api/v1/bootstrap")
                        .param("workspaceId", ws2Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(true))
                .andExpect(jsonPath("$.activeWorkspaceId").value(ws2Id))
                .andExpect(jsonPath("$.bootstrapData.tree[0].name").value("Distributed Systems"))
                .andExpect(jsonPath("$.bootstrapData.inbox[0].title").value("Read Raft paper"))
                .andExpect(jsonPath("$.bootstrapData.statuses").isNotEmpty())
                .andExpect(jsonPath("$.bootstrapData.tasks[0].title").value("Implement Raft leader election"))
                .andExpect(jsonPath("$.bootstrapData.cycles[0].name").value("W50 Consensus Sprint"))
                .andReturn();
        JsonNode ws2Payload = objectMapper.readTree(bootstrapWs2.getResponse().getContentAsString());
        assertThat(ws2Payload.get("workspaces").size()).isGreaterThanOrEqualTo(2);

        // 6. Unknown workspaceId gracefully falls back to the first owned workspace
        mockMvc.perform(get("/api/v1/bootstrap")
                        .param("workspaceId", UUID.randomUUID().toString())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(true))
                .andExpect(jsonPath("$.activeWorkspaceId").value(ws1Id));

        // 7. Logout immediately evicts warm auth cache -> next call with old token is 401 at 0ms
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }

    private String createWorkspace(String accessToken, String name, String prefix) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"issuePrefix\":\"" + prefix + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }
}
