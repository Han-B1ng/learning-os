package com.learningos;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Shared Testcontainers PostgreSQL base for integration tests.
 * Uses a single reusable container per JVM test run to keep execution fast.
 */
@ActiveProfiles("test")
public abstract class AbstractPostgresIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("learning_os_test")
            .withUsername("learning_os_test")
            .withPassword("learning_os_test");

    static {
        POSTGRES.start();
    }
}
