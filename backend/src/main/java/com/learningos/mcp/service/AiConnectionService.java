package com.learningos.mcp.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.RequestActor;
import com.learningos.common.identity.RequestActorContext;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.common.web.UnauthorizedException;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.mcp.dto.CreateAiConnectionRequest;
import com.learningos.mcp.entity.AiConnectionEntity;
import com.learningos.mcp.mapper.AiConnectionMapper;
import com.learningos.mcp.vo.AiConnectionResponse;
import com.learningos.mcp.vo.CreateAiConnectionResponse;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AiConnectionService {

    public static final String TOKEN_PREFIX = "los_mcp_";
    public static final Set<String> ALLOWED_PERMISSIONS = Set.of("read", "capture", "write", "organize");

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_RANDOM_BYTES = 32;
    private static final int STORED_PREFIX_LENGTH = 16;

    private final CurrentUserProvider currentUserProvider;
    private final UserIdentityApi userIdentityApi;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final AiConnectionMapper aiConnectionMapper;

    public AiConnectionService(
            CurrentUserProvider currentUserProvider,
            UserIdentityApi userIdentityApi,
            WorkspaceAccessApi workspaceAccessApi,
            AiConnectionMapper aiConnectionMapper
    ) {
        this.currentUserProvider = currentUserProvider;
        this.userIdentityApi = userIdentityApi;
        this.workspaceAccessApi = workspaceAccessApi;
        this.aiConnectionMapper = aiConnectionMapper;
    }

    @Transactional
    public CreateAiConnectionResponse createConnection(CreateAiConnectionRequest request) {
        rejectIfAiActor();
        CurrentUser user = currentUserProvider.requireCurrentUser();
        userIdentityApi.ensureUserExists(user);

        List<String> normalizedPermissions = validateAndNormalizePermissions(request.permissions());
        for (UUID workspaceId : request.workspaceIds()) {
            workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        }

        String plainTextToken = generatePlainTextToken();
        String tokenPrefix = plainTextToken.substring(0, Math.min(STORED_PREFIX_LENGTH, plainTextToken.length()));
        String tokenSha256 = sha256Hex(plainTextToken);

        AiConnectionEntity entity = new AiConnectionEntity();
        entity.setOwnerUserId(user.id());
        entity.setName(request.name().trim());
        entity.setProvider(request.provider().trim());
        entity.setTokenPrefix(tokenPrefix);
        entity.setTokenSha256(tokenSha256);
        entity.setPermissions(normalizedPermissions);
        entity.setExpiresAt(request.expiresAt());
        aiConnectionMapper.insert(entity);

        List<UUID> sortedWorkspaceIds = request.workspaceIds().stream().sorted().toList();
        for (UUID wsId : sortedWorkspaceIds) {
            aiConnectionMapper.insertWorkspaceScope(entity.getId(), wsId);
        }

        return new CreateAiConnectionResponse(toResponse(entity, sortedWorkspaceIds), plainTextToken);
    }

    public List<AiConnectionResponse> listConnections() {
        rejectIfAiActor();
        CurrentUser user = currentUserProvider.requireCurrentUser();
        return aiConnectionMapper.findByOwnerOrdered(user.id()).stream()
                .map(entity -> toResponse(entity, aiConnectionMapper.findWorkspaceIds(entity.getId())))
                .toList();
    }

    @Transactional
    public AiConnectionResponse revokeConnection(UUID connectionId) {
        rejectIfAiActor();
        CurrentUser user = currentUserProvider.requireCurrentUser();

        AiConnectionEntity existing = aiConnectionMapper.findByIdAndOwner(connectionId, user.id());
        if (existing == null) {
            throw new ResourceNotFoundException("AI connection not found");
        }
        aiConnectionMapper.revokeIdempotent(connectionId, user.id(), Instant.now());

        AiConnectionEntity updated = aiConnectionMapper.findByIdAndOwner(connectionId, user.id());
        return toResponse(updated, aiConnectionMapper.findWorkspaceIds(connectionId));
    }

    /**
     * Authenticates an MCP {@code Authorization: Bearer los_mcp_...} header and returns the bound {@link RequestActor}.
     * Always fails closed with {@link UnauthorizedException} when missing, malformed, unknown, revoked, or expired.
     */
    @Transactional
    public RequestActor authenticateBearerToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("Missing Bearer token");
        }
        String token = authorizationHeader.substring("Bearer ".length()).trim();
        if (!token.startsWith(TOKEN_PREFIX) || token.length() <= TOKEN_PREFIX.length()) {
            throw new UnauthorizedException("Invalid AI connection token");
        }

        String tokenSha256 = sha256Hex(token);
        AiConnectionEntity connection = aiConnectionMapper.findByTokenSha256(tokenSha256);
        if (connection == null) {
            throw new UnauthorizedException("Invalid AI connection token");
        }
        Instant now = Instant.now();
        if (connection.getRevokedAt() != null) {
            throw new UnauthorizedException("AI connection has been revoked");
        }
        if (connection.getExpiresAt() != null && !connection.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException("AI connection has expired");
        }

        CurrentUser owner = userIdentityApi.findActiveById(connection.getOwnerUserId())
                .orElseThrow(() -> new UnauthorizedException("AI connection owner is inactive or not found"));

        List<UUID> workspaceIds = aiConnectionMapper.findWorkspaceIds(connection.getId());
        aiConnectionMapper.touchLastUsedAt(connection.getId(), now);

        return RequestActor.forAiConnection(
                owner,
                connection.getId(),
                Set.copyOf(workspaceIds),
                Set.copyOf(connection.getPermissions() != null ? connection.getPermissions() : List.of())
        );
    }

    private void rejectIfAiActor() {
        if (RequestActorContext.get().map(RequestActor::isAiConnection).orElse(false)) {
            throw new UnauthorizedException("AI connections cannot manage authorization");
        }
    }

    private List<String> validateAndNormalizePermissions(Set<String> permissions) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String perm : permissions) {
            if (perm == null || !ALLOWED_PERMISSIONS.contains(perm.trim())) {
                throw new IllegalArgumentException("Unsupported permission value");
            }
            normalized.add(perm.trim());
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("permissions must not be empty");
        }
        return List.copyOf(normalized);
    }

    private static String generatePlainTextToken() {
        byte[] randomBytes = new byte[TOKEN_RANDOM_BYTES];
        SECURE_RANDOM.nextBytes(randomBytes);
        return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private AiConnectionResponse toResponse(AiConnectionEntity entity, List<UUID> workspaceIds) {
        return new AiConnectionResponse(
                entity.getId(),
                entity.getName(),
                entity.getProvider(),
                entity.getTokenPrefix(),
                entity.getPermissions() != null ? entity.getPermissions() : List.of(),
                workspaceIds,
                entity.getLastUsedAt(),
                entity.getExpiresAt(),
                entity.getRevokedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
