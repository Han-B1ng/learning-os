package com.learningos.identity.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.identity.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class UserIdentityServiceImpl implements UserIdentityApi {

    private final UserMapper userMapper;

    public UserIdentityServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public void ensureUserExists(CurrentUser currentUser) {
        userMapper.insertIfAbsent(currentUser.id(), currentUser.email(), currentUser.displayName());
    }

    @Override
    public Optional<CurrentUser> findById(UUID userId) {
        UserMapper.UserRow row = userMapper.findById(userId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new CurrentUser(
                row.getId(),
                row.getEmail(),
                row.getDisplayName(),
                row.getSystemRole()
        ));
    }

    @Override
    public Optional<CurrentUser> findActiveById(UUID userId) {
        UserMapper.UserRow row = userMapper.findById(userId);
        if (row == null || !"active".equals(row.getStatus())) {
            return Optional.empty();
        }
        return Optional.of(new CurrentUser(
                row.getId(),
                row.getEmail(),
                row.getDisplayName(),
                row.getSystemRole()
        ));
    }
}
