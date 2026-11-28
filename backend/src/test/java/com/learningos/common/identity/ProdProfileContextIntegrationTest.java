package com.learningos.common.identity;

import com.learningos.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the full Spring Boot application starts cleanly under the {@code prod} profile
 * without registering {@link FixedTestCurrentUserProvider} (even if {@code enabled=true} is passed)
 * and without failing due to a missing {@link CurrentUserProvider} bean in Stage 0.
 */
@SpringBootTest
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

    @Test
    void prodContextStartsCleanlyWithoutFixedTestIdentityBean() {
        assertThat(applicationContext.getBeansOfType(FixedTestCurrentUserProvider.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(CurrentUserProvider.class)).isEmpty();
    }
}
