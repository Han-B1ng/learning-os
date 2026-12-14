package com.learningos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.identity.service.AdminBootstrapRunner;
import com.learningos.workspace.service.WorkspaceEventBroadcaster;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.auth.jwt-secret=v3-multi-user-jwt-integration-test-signing-secret-32+",
        "learningos.auth.bootstrap-admin-password=admin-bootstrap-secret-pass",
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminBootstrapRunner adminBootstrapRunner;

    @Autowired
    private WorkspaceEventBroadcaster workspaceEventBroadcaster;

    @Test
    void endToEndMultiUserInviteIsolationRotationGraceAndReplayPasswordChangeAndMcpDisable() throws Exception {
        // 1. Bootstrap admin login succeeds
        JsonNode adminLogin = login(ADMIN_EMAIL, ADMIN_PASS, "198.51.100.1");
        String adminAccess = adminLogin.get("accessToken").asText();
        assertThat(adminLogin.at("/session/user/systemRole").asText()).isEqualTo("admin");

        // Admin creates a personal workspace A + node + task + cycle + review + workflow status + AI connection
        MvcResult wsAResult = mockMvc.perform(post("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Admin Private Space\",\"issuePrefix\":\"ADM\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String wsAId = objectMapper.readTree(wsAResult.getResponse().getContentAsString()).get("id").asText();

        MvcResult nodeAResult = mockMvc.perform(post("/api/v1/workspaces/{id}/nodes", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Admin Secret Node\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String nodeAId = objectMapper.readTree(nodeAResult.getResponse().getContentAsString()).get("id").asText();

        MvcResult taskAResult = mockMvc.perform(post("/api/v1/workspaces/{id}/inbox", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Admin Secret Task\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String taskAId = objectMapper.readTree(taskAResult.getResponse().getContentAsString()).get("id").asText();

        MvcResult cycleAResult = mockMvc.perform(post("/api/v1/workspaces/{id}/cycles", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Admin Sprint 1\",\"startDate\":\"2026-01-01\",\"endDate\":\"2026-01-14\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String cycleAId = objectMapper.readTree(cycleAResult.getResponse().getContentAsString()).get("id").asText();

        MvcResult reviewAResult = mockMvc.perform(post("/api/v1/workspaces/{id}/reviews", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nodeId\":\"" + nodeAId + "\",\"outcome\":\"solid\",\"note\":\"Admin notes\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String reviewAId = objectMapper.readTree(reviewAResult.getResponse().getContentAsString()).get("id").asText();

        MvcResult statusesAResult = mockMvc.perform(get("/api/v1/workspaces/{id}/workflow-statuses", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isOk())
                .andReturn();
        String statusAId = objectMapper.readTree(statusesAResult.getResponse().getContentAsString()).get(0).get("id").asText();

        MvcResult adminAiRes = mockMvc.perform(post("/api/v1/ai-connections")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Admin Agent",
                                  "provider": "claude",
                                  "permissions": ["read"],
                                  "workspaceIds": ["%s"]
                                }
                                """.formatted(wsAId)))
                .andExpect(status().isCreated())
                .andReturn();
        String adminAiConnId = objectMapper.readTree(adminAiRes.getResponse().getContentAsString())
                .at("/connection/id").asText();

        // 2. Register without valid invite fails (400) — even for an ALREADY-REGISTERED email (no email enumeration!)
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", "198.51.100.20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "displayName": "Enum Probe",
                                  "password": "Probe-StrongPass1!",
                                  "inviteCode": "LOS-INVALID-CODE"
                                }
                                """.formatted(ADMIN_EMAIL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invite code is invalid, expired, revoked, or exhausted"));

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
                        .header("X-Forwarded-For", "198.51.100.21")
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
        String userBSession1 = userBAuth.at("/session/currentSessionId").asText();

        // 5. Third user reusing the exhausted 1-use invite is rejected
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", "198.51.100.22")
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

        // 6. Comprehensive Multi-Tenant Data Isolation Regression:
        // User B only sees their auto-created default workspace
        MvcResult userBWsRes = mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode userBWorkspaces = objectMapper.readTree(userBWsRes.getResponse().getContentAsString());
        assertThat(userBWorkspaces).hasSize(1);
        String wsBId = userBWorkspaces.get(0).get("id").asText();
        assertThat(wsBId).isNotEqualTo(wsAId);

        // User B cannot read or mutate Admin A's workspace, node, task, cycle, review, workflow, notion, or AI connection
        mockMvc.perform(get("/api/v1/workspaces/{id}/tree", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/workspaces/{id}/nodes/{nodeId}", wsAId, nodeAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\",\"version\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{id}/tasks/{taskId}", wsAId, taskAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/workspaces/{id}/cycles/{cycleId}", wsAId, cycleAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/workspaces/{id}/reviews/{reviewId}", wsAId, reviewAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/workspaces/{id}/workflow-statuses/{statusId}", wsAId, statusAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hijacked\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/workspaces/{id}/integrations/notion", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/workspaces/{id}/integrations/notion", wsAId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"secret_fake\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/ai-connections/{id}/revoke", adminAiConnId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess1)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNotFound());

        // Admin A cannot access User B's workspace either (404)
        mockMvc.perform(get("/api/v1/workspaces/{id}/tree", wsBId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess))
                .andExpect(status().isNotFound());

        // 7. Refresh Rotation: Concurrent Grace Window (<= 8s) vs Replay Fuse (> 8s)
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh1 + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode refreshed = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String userBRefresh2 = refreshed.get("refreshToken").asText();
        String userBAccess2 = refreshed.get("accessToken").asText();
        assertThat(userBRefresh2).isNotEqualTo(userBRefresh1);

        // Concurrent duplicate refresh within grace window succeeds (200) AND does NOT kill userBRefresh2!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.authenticated").value(true));

        // userBAccess2 is still valid after the concurrent grace refresh
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess2))
                .andExpect(status().isOk());

        // Simulate > 8 seconds elapsed on userBSession1 (outside grace window)
        jdbcTemplate.update(
                "UPDATE auth_refresh_sessions SET revoked_at = NOW() - INTERVAL '15 seconds' WHERE id = ?::uuid",
                userBSession1
        );

        // Replay attack outside grace window: triggers 401 AND revokes the entire token family!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh1 + "\"}"))
                .andExpect(status().isUnauthorized());

        // Because the entire token family was revoked on replay, userBRefresh2 AND userBAccess2 are immediately invalid!
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userBRefresh2 + "\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBAccess2))
                .andExpect(status().isUnauthorized());

        // 8. Single-device revoke & revoke-others take effect in 0s AND close SSE immediately!
        JsonNode devA = login("user-b@learningos.local", "UserB-StrongPass1!", "198.51.100.31");
        JsonNode devB = login("user-b@learningos.local", "UserB-StrongPass1!", "198.51.100.32");
        JsonNode devC = login("user-b@learningos.local", "UserB-StrongPass1!", "198.51.100.33");
        String devAAccess = devA.get("accessToken").asText();
        String devBAccess = devB.get("accessToken").asText();
        String devCAccess = devC.get("accessToken").asText();
        UUID devASessionId = UUID.fromString(devA.at("/session/currentSessionId").asText());
        UUID devBSessionId = UUID.fromString(devB.at("/session/currentSessionId").asText());
        UUID devCSessionId = UUID.fromString(devC.at("/session/currentSessionId").asText());

        UUID wsBUuid = UUID.fromString(wsBId);
        UUID userBUuid = UUID.fromString(userBId);
        workspaceEventBroadcaster.subscribe(wsBUuid, userBUuid, devASessionId);
        workspaceEventBroadcaster.subscribe(wsBUuid, userBUuid, devBSessionId);
        workspaceEventBroadcaster.subscribe(wsBUuid, userBUuid, devCSessionId);
        assertThat(workspaceEventBroadcaster.activeSubscriptionCount(wsBUuid)).isEqualTo(3);

        // Device A kicks Device B -> Device B's Access JWT fails 401 IMMEDIATELY (0s) and SSE B closes
        mockMvc.perform(delete("/api/v1/auth/sessions/{id}", devBSessionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devAAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isNoContent());

        assertThat(workspaceEventBroadcaster.activeSubscriptionCount(wsBUuid)).isEqualTo(2);
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devBAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devAAccess))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devCAccess))
                .andExpect(status().isOk());

        // Device A revokes all other sessions -> Device C's Access JWT fails 401 IMMEDIATELY (0s), Device A stays alive
        mockMvc.perform(post("/api/v1/auth/sessions/revoke-others")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devAAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revokedCount").value(1));

        assertThat(workspaceEventBroadcaster.activeSubscriptionCount(wsBUuid)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devCAccess))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + devAAccess))
                .andExpect(status().isOk());

        // 9. Password change revokes other devices & bumps token_version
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

        // 10. User B creates an MCP AI Connection token and verifies it works on /mcp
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

        // 11. Admin disables User B -> User B's active JWT AND MCP token are BOTH immediately blocked!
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

        // 12. Admin changes password -> old bootstrap password fails & re-running AdminBootstrapRunner never overwrites it
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminAccess)
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + ADMIN_PASS + "\",\"newPassword\":\"Admin-Rotated-Pass-99!\"}"))
                .andExpect(status().isOk());

        // Simulate app restart invoking AdminBootstrapRunner with old env bootstrap password
        adminBootstrapRunner.run(new DefaultApplicationArguments());

        // Old bootstrap password is rejected
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", "198.51.100.40")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"" + ADMIN_PASS + "\"}"))
                .andExpect(status().isUnauthorized());

        // Rotated password still works after bootstrap runner re-execution
        login(ADMIN_EMAIL, "Admin-Rotated-Pass-99!", "198.51.100.41");
    }

    @Test
    void bruteForceLoginAndRegisterRateLimitPerIpAndEmail() throws Exception {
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

        // Register brute-force rate limiting: 5th invalid invite triggers 429 + Retry-After
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .header(HttpHeaders.ORIGIN, ORIGIN)
                            .header("X-Forwarded-For", "198.51.100.99")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "attacker-%d@learningos.local",
                                      "displayName": "Attacker",
                                      "password": "StrongPassword123!",
                                      "inviteCode": "LOS-BRUTE-%04d"
                                    }
                                    """.formatted(i, i)))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/auth/register")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .header("X-Forwarded-For", "198.51.100.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "attacker-4@learningos.local",
                                  "displayName": "Attacker",
                                  "password": "StrongPassword123!",
                                  "inviteCode": "LOS-BRUTE-0004"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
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
