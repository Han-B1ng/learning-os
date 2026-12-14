package com.learningos.common.identity;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.identity.service.JwtCurrentUserProvider;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.task.service.InboxService;
import com.learningos.workspace.service.WorkspaceService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the full Spring Boot application starts cleanly under {@code prod} profile
 * without {@link FixedTestCurrentUserProvider} and without legacy {@code OWNER_AUTH_PASSCODE},
 * wires {@link JwtCurrentUserProvider}, removes {@code /api/v1/auth/unlock},
 * and rejects unauthenticated requests with HTTP 401.
 */
@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.dev-identity.enabled=true",
        "learningos.dev-identity.user-id=01900000-0000-7000-8000-000000000001",
        "learningos.dev-identity.email=prod-check@learningos.local",
        "learningos.dev-identity.display-name=Should Not Register",
        "learningos.auth.jwt-secret=sample-signing-secret-for-tests-only-32chars",
        "learningos.auth.bootstrap-admin-password=sample-bootstrap-admin-pass",
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000002",
        "learningos.owner-auth.email=owner@learningos.local",
        "learningos.owner-auth.display-name=Test Owner",
        "learningos.cors.allowed-origins=https://learning.example"
})
class ProdProfileContextIntegrationTest extends AbstractPostgresIntegrationTest {
    private static final String ORIGIN = "https://learning.example";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String SESSION = "/api/v1/auth/session";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String OWNER_EMAIL = "owner@learningos.local";
    private static final String BOOTSTRAP_PASS = "sample-bootstrap-admin-pass";

    @Autowired
    private UserIdentityApi userIdentityApi;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private CurrentUserProvider currentUserProvider;

    @Autowired
    private WorkspaceService workspaceService;

    @Autowired
    private KnowledgeNodeService knowledgeNodeService;

    @Autowired
    private InboxService inboxService;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void prodContextStartsWithoutLegacyPasscodeAndRejectsUnauthenticatedCalls() throws Exception {
        assertThat(applicationContext.getBeansOfType(FixedTestCurrentUserProvider.class)).isEmpty();
        assertThat(currentUserProvider).isInstanceOf(JwtCurrentUserProvider.class);
        assertThat(currentUserProvider.getCurrentUser()).isEmpty();
        assertThat(workspaceService).isNotNull();
        assertThat(knowledgeNodeService).isNotNull();
        assertThat(inboxService).isNotNull();

        mockMvc.perform(get("/api/v1/workspaces"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/v1/workspaces"));

        // Legacy /api/v1/auth/unlock endpoint must no longer exist or be reachable
        mockMvc.perform(post("/api/v1/auth/unlock")
                        .header(HttpHeaders.ORIGIN, ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passcode\":\"" + BOOTSTRAP_PASS + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/workspaces")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Unauthorized WS\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        UUID randomWs = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/workspaces/{workspaceId}/tree", randomWs))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/workspaces/{workspaceId}/inbox", randomWs)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Should fail 401\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        // Springdoc OpenAPI docs must not be publicly exposed in prod
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isNotFound());

        // AI Connection management must reject unauthenticated & AI-token requests with 401 in prod
        mockMvc.perform(get("/api/v1/ai-connections"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/ai-connections")
                        .header("Authorization", "Bearer los_mcp_fake_token_should_not_auth_rest"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void loginIssuesSecureJwtCookiesAndSessionRestoresOwner() throws Exception {
        mockMvc.perform(get(SESSION))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.authenticated").value(false))
                .andExpect(jsonPath("$.authRequired").value(true))
                .andExpect(jsonPath("$.registrationMode").value("invite_only"));

        Cookie accessCookie = login("192.0.2.10");
        assertThat(accessCookie.getValue()).matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
        UUID ownerId = UUID.fromString("01900000-0000-7000-8000-000000000002");
        assertThat(userIdentityApi.findById(ownerId))
                .contains(new CurrentUser(ownerId, OWNER_EMAIL, "Test Owner", "admin"));
        mockMvc.perform(get("/api/v1/workspaces").cookie(accessCookie)).andExpect(status().isOk());

        mockMvc.perform(get(SESSION).cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.user.email").value(OWNER_EMAIL))
                .andExpect(jsonPath("$.user.systemRole").value("admin"));

        String tamperedVal = accessCookie.getValue().substring(0, accessCookie.getValue().length() - 2) + "XX";
        Cookie tampered = new Cookie("los_access_token", tamperedVal);
        mockMvc.perform(get(SESSION).cookie(tampered))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));
    }

    @Test
    void writeRequiresTrustedOriginOrRefererAndMcpDoesNotAcceptSessionCookie() throws Exception {
        Cookie cookie = login("192.0.2.20");
        mockMvc.perform(post("/api/v1/workspaces").cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ORIGIN_FORBIDDEN"));

        mockMvc.perform(post(LOGOUT).cookie(cookie)
                        .header(HttpHeaders.REFERER, ORIGIN + ".invalid/"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(LOGOUT).cookie(cookie)
                        .header(HttpHeaders.REFERER, ORIGIN + "/settings"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        // After logout, the revoked session's JWT must immediately return 401
        mockMvc.perform(get("/api/v1/workspaces").cookie(cookie))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/mcp").cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"tools/list\",\"id\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedFailuresLimitOnlyTheForwardedClientAddress() throws Exception {
        String victimEmail = "rate-limit-victim@learningos.local";
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(loginRequest(victimEmail, "incorrect-pass", "192.0.2.30"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(loginRequest(victimEmail, "incorrect-pass", "192.0.2.30"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        mockMvc.perform(loginRequest(OWNER_EMAIL, BOOTSTRAP_PASS, "192.0.2.30"))
                .andExpect(status().isTooManyRequests());
    }

    private Cookie login(String address) throws Exception {
        MvcResult result = mockMvc.perform(loginRequest(BOOTSTRAP_PASS, address))
                .andExpect(status().isOk())
                .andReturn();
        List<String> setCookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anySatisfy(h -> {
            assertThat(h).contains("los_access_token=");
            assertThat(h).contains("HttpOnly");
            assertThat(h).contains("Secure");
            assertThat(h).contains("SameSite=Lax");
            assertThat(h).contains("Path=/api");
        });
        assertThat(setCookies).anySatisfy(h -> {
            assertThat(h).contains("los_refresh_token=");
            assertThat(h).contains("HttpOnly");
            assertThat(h).contains("Secure");
            assertThat(h).contains("Path=/api/v1/auth");
        });
        return result.getResponse().getCookie("los_access_token");
    }

    private MockHttpServletRequestBuilder loginRequest(
            String password, String address
    ) {
        return loginRequest(OWNER_EMAIL, password, address);
    }

    private MockHttpServletRequestBuilder loginRequest(
            String email, String password, String address
    ) {
        return post(LOGIN)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "learning.example")
                .header("X-Forwarded-For", address)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }
}
