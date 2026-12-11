package com.learningos.common.identity;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

/**
 * Fixed test identity provider for controlled local development and automated tests only.
 * Strictly restricted to {@code dev} and {@code test} profiles; never available in {@code prod}.
 */
@Component
@Profile("(dev | test) & !prod")
@ConditionalOnExpression("${learningos.dev-identity.enabled:false} and !${learningos.auth.jwt-provider-enabled:false}")
@EnableConfigurationProperties(FixedTestIdentityProperties.class)
public class FixedTestCurrentUserProvider implements CurrentUserProvider {

    private final CurrentUser fixedUser;

    public FixedTestCurrentUserProvider(FixedTestIdentityProperties properties) {
        Objects.requireNonNull(properties.userId(), "learningos.dev-identity.user-id must be configured");
        Objects.requireNonNull(properties.email(), "learningos.dev-identity.email must be configured");
        Objects.requireNonNull(properties.displayName(), "learningos.dev-identity.display-name must be configured");
        this.fixedUser = new CurrentUser(properties.userId(), properties.email(), properties.displayName());
    }

    @Override
    public Optional<CurrentUser> getCurrentUser() {
        return Optional.of(fixedUser);
    }
}
