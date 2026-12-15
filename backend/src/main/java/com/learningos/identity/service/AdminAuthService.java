package com.learningos.identity.service;

import com.learningos.common.event.AuthSessionInvalidatedEvent;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ForbiddenException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.identity.mapper.AuthRefreshSessionMapper;
import com.learningos.identity.mapper.UserInviteMapper;
import com.learningos.identity.mapper.UserMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AdminAuthService {

    private static final String INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final CurrentUserProvider currentUserProvider;
    private final JwtCurrentUserProvider jwtCurrentUserProvider;
    private final UserMapper userMapper;
    private final UserInviteMapper userInviteMapper;
    private final AuthRefreshSessionMapper refreshSessionMapper;
    private final UuidV7IdentifierGenerator idGenerator;
    private final ApplicationEventPublisher eventPublisher;

    public AdminAuthService(
            CurrentUserProvider currentUserProvider,
            JwtCurrentUserProvider jwtCurrentUserProvider,
            UserMapper userMapper,
            UserInviteMapper userInviteMapper,
            AuthRefreshSessionMapper refreshSessionMapper,
            UuidV7IdentifierGenerator idGenerator,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserProvider = currentUserProvider;
        this.jwtCurrentUserProvider = jwtCurrentUserProvider;
        this.userMapper = userMapper;
        this.userInviteMapper = userInviteMapper;
        this.refreshSessionMapper = refreshSessionMapper;
        this.idGenerator = idGenerator;
        this.eventPublisher = eventPublisher;
    }

    public record InviteView(
            UUID id,
            String code,
            String note,
            int maxUses,
            int usedCount,
            int remainingUses,
            String status,
            String createdByEmail,
            String createdByName,
            Instant expiresAt,
            Instant revokedAt,
            Instant createdAt
    ) {
    }

    public record AdminUserView(
            UUID id,
            String email,
            String displayName,
            String systemRole,
            String status,
            Instant createdAt,
            Instant lastLoginAt
    ) {
    }

    public List<InviteView> listInvites() {
        requireAdmin();
        Instant now = Instant.now();
        return userInviteMapper.listAllWithCreator().stream()
                .map(row -> toInviteView(row, now))
                .toList();
    }

    @Transactional
    public InviteView createInvite(String rawNote, Integer rawMaxUses, Integer expiresInHours) {
        CurrentUser admin = requireAdmin();
        int maxUses = rawMaxUses == null ? 1 : rawMaxUses;
        if (maxUses < 1 || maxUses > 1000) {
            throw new IllegalArgumentException("maxUses must be between 1 and 1000");
        }
        String note = rawNote == null ? null : rawNote.trim();
        if (note != null && note.isEmpty()) {
            note = null;
        }
        if (note != null && note.length() > 200) {
            throw new IllegalArgumentException("note must not exceed 200 characters");
        }
        Instant expiresAt = null;
        if (expiresInHours != null) {
            if (expiresInHours < 1 || expiresInHours > 8760) {
                throw new IllegalArgumentException("expiresInHours must be between 1 and 8760");
            }
            expiresAt = Instant.now().plus(Duration.ofHours(expiresInHours));
        }

        UUID id = idGenerator.generateUuid();
        String code = generateInviteCode();
        userInviteMapper.insert(id, code, admin.id(), note, maxUses, expiresAt);

        UserInviteMapper.InviteRow created = userInviteMapper.findById(id);
        return toInviteView(created, Instant.now());
    }

    @Transactional
    public void revokeInvite(UUID inviteId) {
        requireAdmin();
        int updated = userInviteMapper.revokeById(inviteId);
        if (updated == 0) {
            throw new ResourceNotFoundException("Invite not found or already revoked");
        }
    }

    public List<AdminUserView> listUsers() {
        requireAdmin();
        return userMapper.listAllUsers().stream()
                .map(this::toAdminUserView)
                .toList();
    }

    @Transactional
    public AdminUserView updateUserStatus(UUID targetUserId, String rawStatus) {
        CurrentUser admin = requireAdmin();
        String status = rawStatus == null ? "" : rawStatus.trim().toLowerCase();
        if (!"active".equals(status) && !"disabled".equals(status)) {
            throw new IllegalArgumentException("status must be 'active' or 'disabled'");
        }
        if (admin.id().equals(targetUserId) && "disabled".equals(status)) {
            throw new ConflictException("Administrators cannot disable their own account");
        }
        UserMapper.UserRow target = userMapper.findById(targetUserId);
        if (target == null) {
            throw new ResourceNotFoundException("User not found");
        }

        userMapper.updateStatus(targetUserId, status);
        jwtCurrentUserProvider.evictUser(targetUserId);
        if ("disabled".equals(status)) {
            refreshSessionMapper.revokeAllByUser(targetUserId);
            eventPublisher.publishEvent(AuthSessionInvalidatedEvent.allUserSessions(targetUserId));
        }

        UserMapper.UserRow updated = userMapper.findById(targetUserId);
        return toAdminUserView(updated);
    }

    private CurrentUser requireAdmin() {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        if (!user.isAdmin()) {
            throw new ForbiddenException("Administrator privileges required");
        }
        return user;
    }

    private InviteView toInviteView(UserInviteMapper.InviteRow row, Instant now) {
        int remaining = Math.max(0, row.getMaxUses() - row.getUsedCount());
        String status;
        if (row.getRevokedAt() != null) {
            status = "revoked";
        } else if (row.getExpiresAt() != null && !row.getExpiresAt().isAfter(now)) {
            status = "expired";
        } else if (remaining == 0) {
            status = "exhausted";
        } else {
            status = "active";
        }
        return new InviteView(
                row.getId(),
                row.getCode(),
                row.getNote(),
                row.getMaxUses(),
                row.getUsedCount(),
                remaining,
                status,
                row.getCreatedByEmail(),
                row.getCreatedByName(),
                row.getExpiresAt(),
                row.getRevokedAt(),
                row.getCreatedAt()
        );
    }

    private AdminUserView toAdminUserView(UserMapper.UserRow row) {
        return new AdminUserView(
                row.getId(),
                row.getEmail(),
                row.getDisplayName(),
                row.getSystemRole(),
                row.getStatus(),
                row.getCreatedAt(),
                row.getLastLoginAt()
        );
    }

    private static String generateInviteCode() {
        return "LOS-" + randomSegment(4) + "-" + randomSegment(4) + "-" + randomSegment(4);
    }

    private static String randomSegment(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(INVITE_ALPHABET.charAt(SECURE_RANDOM.nextInt(INVITE_ALPHABET.length())));
        }
        return sb.toString();
    }
}
