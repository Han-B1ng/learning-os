package com.learningos.identity.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.identity.mapper.UserMapper;
import org.springframework.stereotype.Service;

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
}
