package com.learningos.common.identity;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;

@Configuration
public class IdentityConfig {

    /**
     * Fallback provider when no concrete authentication provider (e.g. dev/test fixed identity or future Supabase Auth)
     * is registered. Always returns empty so business services can inject {@link CurrentUserProvider} directly and
     * unauthenticated requests fail closed with HTTP 401.
     */
    @Bean
    @ConditionalOnMissingBean(CurrentUserProvider.class)
    public CurrentUserProvider unauthenticatedCurrentUserProvider() {
        return Optional::empty;
    }
}
