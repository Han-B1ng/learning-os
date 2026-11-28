package com.learningos.common.identity;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FixedTestCurrentUserProviderTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(FixedTestCurrentUserProvider.class);

    @Test
    void enabledInDevAndTestProfiles() {
        UUID expectedId = UUID.fromString("01900000-0000-7000-8000-000000000001");
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=test",
                        "learningos.dev-identity.enabled=true",
                        "learningos.dev-identity.user-id=" + expectedId,
                        "learningos.dev-identity.email=test@learningos.local",
                        "learningos.dev-identity.display-name=Test User"
                )
                .run(context -> {
                    assertThat(context).hasSingleBean(CurrentUserProvider.class);
                    CurrentUser user = context.getBean(CurrentUserProvider.class).requireCurrentUser();
                    assertThat(user.id()).isEqualTo(expectedId);
                    assertThat(user.email()).isEqualTo("test@learningos.local");
                    assertThat(user.displayName()).isEqualTo("Test User");
                });
    }

    @Test
    void unavailableInProdProfileEvenIfPropertyIsTrue() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "learningos.dev-identity.enabled=true",
                        "learningos.dev-identity.user-id=01900000-0000-7000-8000-000000000001",
                        "learningos.dev-identity.email=prod@learningos.local",
                        "learningos.dev-identity.display-name=Should Not Load"
                )
                .run(context -> assertThat(context).doesNotHaveBean(CurrentUserProvider.class));
    }
}
