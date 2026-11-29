package com.learningos.common.identity;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.task.service.InboxService;
import com.learningos.workspace.service.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the full Spring Boot application (with all Stage 1 business services injected)
 * starts cleanly under {@code prod} profile without {@link FixedTestCurrentUserProvider},
 * uses the fallback unauthenticated {@link CurrentUserProvider}, and rejects business calls with 401.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles(value = "prod", inheritProfiles = false)
@TestPropertySource(properties = {
        "learningos.dev-identity.enabled=true",
        "learningos.dev-identity.user-id=01900000-0000-7000-8000-000000000001",
        "learningos.dev-identity.email=prod-check@learningos.local",
        "learningos.dev-identity.display-name=Should Not Register"
})
class ProdProfileContextIntegrationTest extends AbstractPostgresIntegrationTest {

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
    void prodContextStartsWithBusinessServicesAndFallbackReturns401() throws Exception {
        assertThat(applicationContext.getBeansOfType(FixedTestCurrentUserProvider.class)).isEmpty();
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
}
