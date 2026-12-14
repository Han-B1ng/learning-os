package com.learningos.identity.service;

import com.learningos.common.identity.AuthProperties;
import com.learningos.common.identity.FixedTestIdentityProperties;
import com.learningos.common.identity.OwnerAuthProperties;
import com.learningos.identity.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Bootstraps the initial system administrator account idempotently without ever overwriting
 * an existing {@code password_hash} after the admin changes their password.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final AuthProperties authProperties;
    private final OwnerAuthProperties ownerAuthProperties;
    private final FixedTestIdentityProperties devIdentityProperties;
    private final Environment environment;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrapRunner(
            AuthProperties authProperties,
            OwnerAuthProperties ownerAuthProperties,
            FixedTestIdentityProperties devIdentityProperties,
            Environment environment,
            UserMapper userMapper,
            PasswordEncoder passwordEncoder
    ) {
        this.authProperties = authProperties;
        this.ownerAuthProperties = ownerAuthProperties;
        this.devIdentityProperties = devIdentityProperties;
        this.environment = environment;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String rawPassword = authProperties.bootstrapAdminPassword();
        if (rawPassword == null || rawPassword.isBlank()) {
            rawPassword = ownerAuthProperties.passcode();
        }
        String encodedPassword = (rawPassword != null && !rawPassword.isBlank())
                ? passwordEncoder.encode(rawPassword)
                : null;

        if (ownerAuthProperties.userId() != null
                && ownerAuthProperties.email() != null
                && !ownerAuthProperties.email().isBlank()) {
            String displayName = (ownerAuthProperties.displayName() != null && !ownerAuthProperties.displayName().isBlank())
                    ? ownerAuthProperties.displayName()
                    : "Owner";
            bootstrapAdmin(ownerAuthProperties.userId(), ownerAuthProperties.email(), displayName, encodedPassword);
            return;
        }

        if (environment.acceptsProfiles(Profiles.of("(dev | test) & !prod"))
                && devIdentityProperties.enabled()
                && devIdentityProperties.userId() != null
                && devIdentityProperties.email() != null
                && !devIdentityProperties.email().isBlank()) {
            String displayName = (devIdentityProperties.displayName() != null && !devIdentityProperties.displayName().isBlank())
                    ? devIdentityProperties.displayName()
                    : "Dev User";
            bootstrapAdmin(devIdentityProperties.userId(), devIdentityProperties.email(), displayName, encodedPassword);
        }
    }

    private void bootstrapAdmin(UUID userId, String email, String displayName, String encodedPassword) {
        UserMapper.UserRow existing = userMapper.findById(userId);
        userMapper.upsertBootstrapAdmin(userId, email.trim(), displayName.trim(), encodedPassword);
        if (encodedPassword == null && (existing == null || existing.getPasswordHash() == null)) {
            log.warn("Bootstrap admin {} has no password_hash configured; set AUTH_BOOTSTRAP_ADMIN_PASSWORD for initial login setup.",
                    email.trim());
        } else {
            log.info("Ensured bootstrap admin account exists for {}", email.trim());
        }
    }
}
