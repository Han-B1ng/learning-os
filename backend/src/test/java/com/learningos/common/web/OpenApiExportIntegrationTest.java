package com.learningos.common.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.learningos.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exports the generated OpenAPI 3 specification to {@code backend/openapi.json} during build/test
 * so frontend clients can consume an always-up-to-date contract.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiExportIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exportsDeterministicOpenApiJsonWithAllStage1Paths() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String rawJson = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        ObjectMapper canonicalMapper = new ObjectMapper()
                .enable(SerializationFeature.INDENT_OUTPUT)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

        Object parsedObj = canonicalMapper.readValue(rawJson, Object.class);
        String formatted = canonicalMapper.writeValueAsString(parsedObj) + "\n";

        JsonNode root = canonicalMapper.readTree(formatted);
        JsonNode paths = root.get("paths");
        assertThat(paths).isNotNull();
        assertThat(paths.has("/api/v1/health")).isTrue();
        assertThat(paths.has("/api/v1/openapi.json")).isTrue();
        assertThat(paths.path("/api/v1/mcp/skill.md")
                .at("/get/responses/200/content/text~1markdown/schema/type").asText()).isEqualTo("string");
        assertThat(paths.has("/api/v1/bootstrap")).isTrue();
        assertThat(paths.has("/api/v1/auth/session")).isTrue();
        assertThat(paths.has("/api/v1/auth/login")).isTrue();
        assertThat(paths.has("/api/v1/auth/register")).isTrue();
        assertThat(paths.has("/api/v1/auth/refresh")).isTrue();
        assertThat(paths.has("/api/v1/auth/unlock")).isFalse();
        assertThat(paths.has("/api/v1/auth/logout")).isTrue();
        assertThat(paths.has("/api/v1/auth/profile")).isTrue();
        assertThat(paths.has("/api/v1/auth/change-password")).isTrue();
        assertThat(paths.has("/api/v1/auth/sessions")).isTrue();
        assertThat(paths.has("/api/v1/auth/sessions/{sessionId}")).isTrue();
        assertThat(paths.has("/api/v1/auth/sessions/revoke-others")).isTrue();
        assertThat(paths.has("/api/v1/admin/invites")).isTrue();
        assertThat(paths.has("/api/v1/admin/invites/{inviteId}")).isTrue();
        assertThat(paths.has("/api/v1/admin/users")).isTrue();
        assertThat(paths.has("/api/v1/admin/users/{userId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tree")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}")).isTrue();
        assertThat(paths.get("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}").has("delete")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/trash")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/move")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/inbox")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/statuses")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/organize")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/archive")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/unarchive")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/trash")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/restore")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/links")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/links/{nodeId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/archive")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/unarchive")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/trash")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/restore")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/events")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/links")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/links")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/links/{linkId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/graph")).isTrue();
        assertThat(paths.path("/api/v1/workspaces/{workspaceId}/graph/search")
                .at("/get/responses/200/content/application~1json/schema/items/$ref").asText())
                .isEqualTo("#/components/schemas/KnowledgeSearchHit");
        assertThat(paths.path("/api/v1/workspaces/{workspaceId}/export.zip")
                .at("/get/responses/200/content/application~1zip/schema/format").asText()).isEqualTo("binary");
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/local-graph")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/nodes/{nodeId}/backlinks")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/from-template")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/dependencies")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/tasks/{taskId}/dependencies/{blockerTaskId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/resources")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/resources/{resourceId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/views")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/views/{viewId}")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/templates")).isTrue();
        assertThat(paths.has("/api/v1/workspaces/{workspaceId}/templates/{templateId}")).isTrue();
        JsonNode activityParameters = paths.path("/api/v1/workspaces/{workspaceId}/activities").path("get").path("parameters");
        assertThat(activityParameters.findValuesAsText("name")).contains("entityType", "entityId", "limit", "cursor");
        for (String commentPath : new String[]{"tasks/{taskId}/comments", "nodes/{nodeId}/comments"}) {
            JsonNode post = paths.path("/api/v1/workspaces/{workspaceId}/" + commentPath).path("post");
            assertThat(post.at("/requestBody/content/application~1json/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/CreateCommentRequest");
            assertThat(post.at("/responses/201/content/*~1*/schema/$ref").asText())
                    .isEqualTo("#/components/schemas/ActivityLogResponse");
        }
        assertThat(paths.has("/api/v1/ai-connections")).isTrue();
        assertThat(paths.has("/api/v1/ai-connections/{connectionId}/revoke")).isTrue();
        assertThat(paths.has("/mcp")).isTrue();

        Path outputPath = resolveBackendOpenApiPath();
        Files.writeString(outputPath, formatted, StandardCharsets.UTF_8);
        assertThat(Files.exists(outputPath)).isTrue();
        assertThat(Files.size(outputPath)).isGreaterThan(500);
    }

    private Path resolveBackendOpenApiPath() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.exists(cwd.resolve("pom.xml"))) {
            return cwd.resolve("openapi.json");
        }
        return cwd.resolve("backend").resolve("openapi.json");
    }
}
