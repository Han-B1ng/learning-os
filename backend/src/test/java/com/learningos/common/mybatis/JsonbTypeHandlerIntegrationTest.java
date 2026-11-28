package com.learningos.common.mybatis;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class JsonbTypeHandlerIntegrationTest extends AbstractPostgresIntegrationTest {

    @TestConfiguration
    @MapperScan("com.learningos.common.mybatis")
    static class TestMapperConfig {
    }

    @Autowired
    private JsonbRoundTripTestMapper mapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UuidV7IdentifierGenerator idGenerator;

    @Test
    void roundTripsNestedJsonbViaMyBatisTypeHandler() {
        UUID userId = idGenerator.generateUuid();
        UUID workspaceId = idGenerator.generateUuid();
        UUID statusId = idGenerator.generateUuid();
        UUID taskId = idGenerator.generateUuid();

        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (?, ?, ?)",
                userId, "jsonb-" + userId + "@learningos.local", "JSONB Tester"
        );
        jdbcTemplate.update(
                "INSERT INTO workspaces (id, owner_user_id, name) VALUES (?, ?, ?)",
                workspaceId, userId, "JSONB Workspace"
        );
        jdbcTemplate.update(
                """
                INSERT INTO workflow_statuses (id, workspace_id, name, color, category, sort)
                VALUES (?, ?, 'Backlog', '#94a3b8', 'backlog', 0)
                """,
                statusId, workspaceId
        );

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("field_difficulty", "hard");
        payload.put("field_estimated_minutes", 90);
        payload.put("field_verified", true);
        payload.put("field_tags", List.of("postgres", "jsonb", "uuidv7"));
        payload.put("field_meta", Map.of("source", "book", "chapter", 4));

        int inserted = mapper.insertTaskWithCustomFields(taskId, workspaceId, "JSONB Roundtrip Task", statusId, payload);
        assertThat(inserted).isEqualTo(1);

        JsonbRoundTripTestMapper.TaskCustomFieldsRow row = mapper.findById(taskId);
        assertThat(row).isNotNull();
        assertThat(row.getId()).isEqualTo(taskId);
        assertThat(row.getCustomFields()).isEqualTo(payload);
    }
}
