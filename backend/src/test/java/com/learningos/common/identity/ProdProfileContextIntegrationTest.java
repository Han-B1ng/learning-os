package com.learningos.common.identity;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.identity.api.UserIdentityApi;
import jakarta.servlet.http.Cookie;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.task.service.InboxService;
import com.learningos.workspace.service.WorkspaceService;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the full Spring Boot application (with all Stage 1 business services injected)
 * starts cleanly under {@code prod} profile without {@link FixedTestCurrentUserProvider},
 * wires the owner session provider, and rejects unauthenticated requests with HTTP 401.
 */
@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.dev-identity.enabled=true",
        "learningos.dev-identity.user-id=01900000-0000-7000-8000-000000000001",
        "learningos.dev-identity.email=prod-check@learningos.local",
        "learningos.dev-identity.display-name=Should Not Register",
        "learningos.owner-auth.passcode=sample-passcode-for-tests",
        "learningos.owner-auth.session-secret=sample-signing-secret-for-tests-only",
        "learningos.owner-auth.user-id=01900000-0000-7000-8000-000000000002",
        "learningos.owner-auth.email=owner@learningos.local",
        "learningos.owner-auth.display-name=Test Owner",
        "learningos.cors.allowed-origins=https://learning.example"
})
class ProdProfileContextIntegrationTest extends AbstractPostgresIntegrationTest {
    private static final String ORIGIN = "https://learning.example";
    private static final String UNLOCK = "/api/v1/auth/unlock";
    private static final String SESSION = "/api/v1/auth/session";
    private static final String LOGOUT = "/api/v1/auth/logout";
    private static final String PASSCODE = "sample-passcode-for-tests";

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
    void prodContextStartsWithBusinessServicesAndRejectsUnauthenticatedCalls() throws Exception {
        assertThat(applicationContext.getBeansOfType(FixedTestCurrentUserProvider.class)).isEmpty();
        assertThat(currentUserProvider).isInstanceOf(OwnerSessionCurrentUserProvider.class);
        assertThat(currentUserProvider.getCurrentUser()).isEmpty();
        assertThat(workspaceService).isNotNull();
        assertThat(knowledgeNodeService).isNotNull();
        assertThat(inboxService).isNotNull();

        mockMvc.perform(get("/api/v1/workspaces"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/v1/workspaces"));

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
    void unlockIssuesSecureCookieAndSessionRestoresOwner() throws Exception {
        mockMvc.perform(get(SESSION))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.authenticated").value(false))
                .andExpect(jsonPath("$.authRequired").value(true));

        Cookie cookie = unlock("192.0.2.10");
        assertThat(cookie.getValue()).matches("v1\\.\\d+\\.\\d+\\.[A-Za-z0-9_-]+");
        UUID ownerId = UUID.fromString("01900000-0000-7000-8000-000000000002");
        assertThat(userIdentityApi.findById(ownerId))
                .contains(new CurrentUser(ownerId, "owner@learningos.local", "Test Owner"));
        mockMvc.perform(get("/api/v1/workspaces").cookie(cookie)).andExpect(status().isOk());

        mockMvc.perform(get(SESSION).cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.user.email").value("owner@learningos.local"));

        Cookie tampered = new Cookie("los_session", cookie.getValue().replaceFirst("v1", "v2"));
        mockMvc.perform(get(SESSION).cookie(tampered))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false));
    }

    @Test
    void writeRequiresTrustedOriginOrRefererAndMcpDoesNotAcceptSessionCookie() throws Exception {
        Cookie cookie = unlock("192.0.2.20");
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

        mockMvc.perform(post("/mcp").cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jsonrpc\":\"2.0\",\"method\":\"tools/list\",\"id\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedFailuresLimitOnlyTheForwardedClientAddress() throws Exception {
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(unlockRequest("incorrect", "192.0.2.30"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(unlockRequest("incorrect", "192.0.2.30"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        mockMvc.perform(unlockRequest(PASSCODE, "192.0.2.30"))
                .andExpect(status().isTooManyRequests());
        unlock("192.0.2.31");
    }

    private Cookie unlock(String address) throws Exception {
        return mockMvc.perform(unlockRequest(PASSCODE, address))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Secure")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Path=/api")))
                .andReturn().getResponse().getCookie("los_session");
    }

    private MockHttpServletRequestBuilder unlockRequest(
            String passcode, String address
    ) {
        return post(UNLOCK)
                .header(HttpHeaders.ORIGIN, ORIGIN)
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "learning.example")
                .header("X-Forwarded-For", address)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"passcode\":\"" + passcode + "\"}");
    }
}
