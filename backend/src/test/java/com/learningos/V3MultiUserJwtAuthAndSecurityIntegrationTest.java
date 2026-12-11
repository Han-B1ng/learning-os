package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.owner-auth.enabled=true",
        "learningos.owner-auth.passcode=admin-bootstrap-secret-pass",
        "learningos.owner-auth.session-secret=v3-multi-user-jwt-integration-test-signing-secret-32+",
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000099",
        "learningos.owner-auth.email=admin@learningos.local",
        "learningos.owner-auth.display-name=System Admin",
        "learningos.cors.allowed-origins=https://learning.example"
})
class V3MultiUserJwtAuthAndSecurityIntegrationTest extends AbstractPostgresIntegrationTest {

    private static final String ORIGIN = "https://learning.example";
    private static final String ADMIN_EMAIL = "admin@learningos.local";
    private static final String ADMIN_PASS = "admin-bootstrap-secret-pass";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void endToEndMultiUserInviteIsolationRotationReplayPasswordChangeAndMcpDisable() throws Exception {
        // 1. Bootstrap admin login succeeds
        JsonNode adminLogin = login(ADMIN_EMAIL, ADMIN_PASS, "198.51.100.1");
        String adminAccess = adminLogin.get("accessToken").asText();
        assertThat(adminLogin.at("/session/user/systemRole").asText()).isEqualTo("admin");

        // Admin creates a personal workspace A
        MvcResult wsAResult = mockMvc.perform(post("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Admin Private Space\",\"issuePrefix\":\"ADM\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String wsAId = objectMapper.readTree(wsAResult.getResponse().getContentAsString()).get("id").asText();

        // 2. Register without valid invite fails (400)
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "user-b@learningos.local",
                                  "displayName": "User B",
                                  "password": "UserB-StrongPass1!",
                                  "inviteCode": "LOS-INVALID-CODE"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 3. Admin creates a 1-use invite code
        MvcResult inviteRes = mockMvc.perform(post("/api/v1/admin/invites")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"For User B\",\"maxUses\":1,\"expiresInHours\":24}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxUses").value(1))
                .andExpect(jsonPath("$.remainingUses").value(1))
                .andReturn();
        String inviteCode = objectMapper.readTree(inviteRes.getResponse().getContentAsString()).get("code").asText();
        assertThat(inviteCode).startsWith("LOS-");

        // 4. User B registers with invite -> succeeds & automatically owns a default personal workspace
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "user-b@learningos.local",
                                  "displayName": "User B",
                                  "password": "UserB-StrongPass1!",
                                  "inviteCode": "%s",
                                  "deviceLabel": "User B Laptop"
                                }
                                """.formatted(inviteCode)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.session.user.email").value("user-b@learningos.local"))
                .andExpect(jsonPath("$.session.user.systemRole").value("user"))
                .andReturn();
        JsonNode userBAuth = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String userBId = userBAuth.at("/session/user/id").asText();
        String userBAccess1 = userBAuth.get("accessToken").asText();
        String userBRefresh1 = userBAuth.get("refreshToken").asText();

        // 5. Third user reusing the exhausted 1-use invite is rejected
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "user-c@learningos.local",
                                  "displayName": "User C",
                                  "password": "UserC-StrongPass1!",
                                  "inviteCode": "%s"
                                }
                                """.formatted(inviteCode)))
                .andExpect(status().isBadRequest());

        // Non-admin User B is forbidden from admin endpoints (403)
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isForbidden());

        // 6. Multi-tenant isolation: User B only sees their auto-created default workspace
        MvcResult userBWsRes = mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode userBWorkspaces = objectMapper.readTree(userBWsRes.getResponse().getContentAsString());
        assertThat(userBWorkspaces).hasSize(1);
        String wsBId = userBWorkspaces.get(0).get("id").asText();
        assertThat(wsBId).isNotEqualTo(wsAId);

        // User B cannot access Admin A's workspace (tree, tasks, graph, notion -> all 404)
        mockMvc.perform(get("/api/v1/workspaces/{id}/tree", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{id}/tasks", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{id}/graph", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{id}/integrations/notion", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());

        // Admin A cannot access User B's workspace either (404)
        mockMvc.perform(get("/api/v1/workspaces/{id}/tree", wsBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isNotFound());

        // 7. Refresh Rotation & Replay Fuse
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode refreshed = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String userBRefresh2 = refreshed.get("refreshToken").asText();
        assertThat(userBRefresh2).isNotEqualTo(userBRefresh1);

        // Replay attack: re-submitting the already-rotated userBRefresh1 triggers 401 AND revokes the entire family!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Because the entire token family was revoked on replay, userBRefresh2 is ALSO now invalid!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh2 + "\"}"))
                .andExpect(status().isUnauthorized());

        // 8. Password change revokes other devices & bumps token_version
        JsonNode dev1 = login("user-b@learningos.local", "UserB-StrongPass1!", "198.51.100.10");
        JsonNode dev2 = login("user-b@learningos.local", "UserB-StrongPass1!", "198.51.100.11");
        String dev1Access = dev1.get("accessToken").asText();
        String dev2Access = dev2.get("accessToken").asText();
        String dev2Refresh = dev2.get("refreshToken").asText();

        MvcResult changePwdRes = mockMvc.perform(post("/api/v1/auth/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dev1Access)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"UserB-StrongPass1!\",\"newPassword\":\"UserB-NewPass2!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String dev1NewAccess = objectMapper.readTree(changePwdRes.getResponse().getContentAsString())
                .get("accessToken").asText();

        // Device 2's old JWT and refresh token are immediately invalidated
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dev2Access))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + dev2Refresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // Device 1's newly issued JWT works
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dev1NewAccess))
                .andExpect(status().isOk());

        // 9. User B creates an MCP AI Connection token and verifies it works on /mcp
        MvcResult aiConnRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dev1NewAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "User B Agent",
                                  "provider": "claude",
                                  "permissions": ["read"],
                                  "workspaceIds": ["%s"]
                                }
                                """.formatted(wsBId)))
                .andExpect(status().isCreated())
                .andReturn();
        String mcpToken = objectMapper.readTree(aiConnRes.getResponse().getContentAsString())
                .get("plainTextToken").asText();

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mcpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"tools/list\",\"id\":1}"))
                .andExpect(status().isOk());

        // 10. Admin disables User B -> User B's active JWT AND MCP token are BOTH immediately blocked!
        mockMvc.perform(patch("/api/v1/admin/users/{userId}", userBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"disabled\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("disabled"));

        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dev1NewAccess))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/mcp")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mcpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"tools/list\",\"id\":2}"))
                .andExpect(status().isUnauthorized());

        // Admin cannot disable self (409)
        String adminId = adminLogin.at("/session/user/id").asText();
        mockMvc.perform(patch("/api/v1/admin/users/{userId}", adminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"disabled\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void bruteForceLoginRateLimitsPerIpAndEmailWithoutBlockingOtherClients() throws Exception {
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header(HttpHeaders.ORIGIN, ORIGIN)
                            .header("X-Forwarded-For", "198.51.100.77")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"unknown-victim@learningos.local\",\"password\":\"wrong-pass\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", "198.51.100.77")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"unknown-victim@learningos.local\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        // Another IP with the valid admin account is NOT blocked!
        JsonNode adminOk = login(ADMIN_EMAIL, ADMIN_PASS, "198.51.100.88");
        assertThat(adminOk.at("/session/authenticated").asBoolean()).isTrue();
    }

    private JsonNode login(String email, String password, String ip) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie accessCookie = res.getResponse().getCookie("los_access_token");
        assertThat(accessCookie).isNotNull();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }
}
