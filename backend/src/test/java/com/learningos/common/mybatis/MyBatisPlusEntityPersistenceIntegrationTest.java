package com.learningos.common.mybatis;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MyBatisPlusEntityPersistenceIntegrationTest extends AbstractPostgresIntegrationTest {

    @TestConfiguration
    @MapperScan("com.learningos.common.mybatis")
    static class TestMapperConfig {
    }

    @Autowired
    private TestWorkspaceMapper workspaceMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UuidV7IdentifierGenerator idGenerator;

    @Test
    void insertsEntityWithAutoFilledUuidV7PrimaryKeyAndUpdatesUpdatedAt() throws InterruptedException {
        UUID userId = idGenerator.generateUuid();
        jdbcTemplate.update(
                "INSERT INTO users (id, email, display_name) VALUES (?, ?, ?)",
                userId, "mp-" + userId + "@learningos.local", "MP Tester"
        );

        TestWorkspaceEntity entity = new TestWorkspaceEntity();
        entity.setOwnerUserId(userId);
        entity.setName("Initial Workspace");

        // Primary key is null before insert; LearningOsMetaObjectHandler must fill a UUID v7
        assertThat(entity.getId()).isNull();
        int inserted = workspaceMapper.insert(entity);
        assertThat(inserted).isEqualTo(1);
        assertThat(entity.getId()).isNotNull();
        assertThat(entity.getId().version()).isEqualTo(7);
        assertThat(entity.getId().variant()).isEqualTo(2);
        assertThat(entity.getCreatedAt()).isNotNull();
        assertThat(entity.getUpdatedAt()).isNotNull();

        // Confirm persisted as PostgreSQL native uuid and readable via BaseMapper.selectById
        TestWorkspaceEntity loaded = workspaceMapper.selectById(entity.getId());
        assertThat(loaded).isNotNull();
        assertThat(loaded.getId()).isEqualTo(entity.getId());
        assertThat(loaded.getOwnerUserId()).isEqualTo(userId);
        assertThat(loaded.getName()).isEqualTo("Initial Workspace");
        Instant originalUpdatedAt = loaded.getUpdatedAt();
        assertThat(originalUpdatedAt).isNotNull();

        // Wait briefly so clock advances before update
        Thread.sleep(20);

        loaded.setName("Renamed Workspace");
        int updated = workspaceMapper.updateById(loaded);
        assertThat(updated).isEqualTo(1);

        TestWorkspaceEntity reloaded = workspaceMapper.selectById(entity.getId());
        assertThat(reloaded.getName()).isEqualTo("Renamed Workspace");
        assertThat(reloaded.getUpdatedAt()).isAfter(originalUpdatedAt);
        assertThat(reloaded.getCreatedAt()).isEqualTo(loaded.getCreatedAt());
    }
}
