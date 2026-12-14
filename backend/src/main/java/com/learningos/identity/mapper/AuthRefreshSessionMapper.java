package com.learningos.identity.mapper;

import com.learningos.common.mybatis.UuidTypeHandler;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.ResultMap;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface AuthRefreshSessionMapper {

    class RefreshSessionRow {
        private UUID id;
        private UUID userId;
        private UUID tokenFamilyId;
        private String tokenSha256;
        private String deviceLabel;
        private String userAgent;
        private String ipSummary;
        private Instant lastActiveAt;
        private Instant expiresAt;
        private Instant revokedAt;
        private UUID replacedById;
        private Instant createdAt;
        private Instant updatedAt;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public UUID getUserId() {
            return userId;
        }

        public void setUserId(UUID userId) {
            this.userId = userId;
        }

        public UUID getTokenFamilyId() {
            return tokenFamilyId;
        }

        public void setTokenFamilyId(UUID tokenFamilyId) {
            this.tokenFamilyId = tokenFamilyId;
        }

        public String getTokenSha256() {
            return tokenSha256;
        }

        public void setTokenSha256(String tokenSha256) {
            this.tokenSha256 = tokenSha256;
        }

        public String getDeviceLabel() {
            return deviceLabel;
        }

        public void setDeviceLabel(String deviceLabel) {
            this.deviceLabel = deviceLabel;
        }

        public String getUserAgent() {
            return userAgent;
        }

        public void setUserAgent(String userAgent) {
            this.userAgent = userAgent;
        }

        public String getIpSummary() {
            return ipSummary;
        }

        public void setIpSummary(String ipSummary) {
            this.ipSummary = ipSummary;
        }

        public Instant getLastActiveAt() {
            return lastActiveAt;
        }

        public void setLastActiveAt(Instant lastActiveAt) {
            this.lastActiveAt = lastActiveAt;
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }

        public void setExpiresAt(Instant expiresAt) {
            this.expiresAt = expiresAt;
        }

        public Instant getRevokedAt() {
            return revokedAt;
        }

        public void setRevokedAt(Instant revokedAt) {
            this.revokedAt = revokedAt;
        }

        public UUID getReplacedById() {
            return replacedById;
        }

        public void setReplacedById(UUID replacedById) {
            this.replacedById = replacedById;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
            this.createdAt = createdAt;
        }

        public Instant getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(Instant updatedAt) {
            this.updatedAt = updatedAt;
        }
    }

    @Insert("""
            INSERT INTO auth_refresh_sessions (
                id, user_id, token_family_id, token_sha256, device_label, user_agent, ip_summary,
                last_active_at, expires_at, created_at, updated_at
            )
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{tokenFamilyId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{tokenSha256},
                #{deviceLabel},
                #{userAgent},
                #{ipSummary},
                NOW(),
                #{expiresAt},
                NOW(),
                NOW()
            )
            """)
    int insert(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("tokenFamilyId") UUID tokenFamilyId,
            @Param("tokenSha256") String tokenSha256,
            @Param("deviceLabel") String deviceLabel,
            @Param("userAgent") String userAgent,
            @Param("ipSummary") String ipSummary,
            @Param("expiresAt") Instant expiresAt
    );

    @Select("""
            SELECT id, user_id, token_family_id, token_sha256, device_label, user_agent, ip_summary,
                   last_active_at, expires_at, revoked_at, replaced_by_id, created_at, updated_at
            FROM auth_refresh_sessions
            WHERE token_sha256 = #{tokenSha256}
            FOR UPDATE
            """)
    @Results(id = "refreshSessionRowMap", value = {
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "user_id", property = "userId", typeHandler = UuidTypeHandler.class),
            @Result(column = "token_family_id", property = "tokenFamilyId", typeHandler = UuidTypeHandler.class),
            @Result(column = "token_sha256", property = "tokenSha256"),
            @Result(column = "device_label", property = "deviceLabel"),
            @Result(column = "user_agent", property = "userAgent"),
            @Result(column = "ip_summary", property = "ipSummary"),
            @Result(column = "last_active_at", property = "lastActiveAt"),
            @Result(column = "expires_at", property = "expiresAt"),
            @Result(column = "revoked_at", property = "revokedAt"),
            @Result(column = "replaced_by_id", property = "replacedById", typeHandler = UuidTypeHandler.class),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt")
    })
    RefreshSessionRow findByTokenSha256ForUpdate(@Param("tokenSha256") String tokenSha256);

    @Select("""
            SELECT id, user_id, token_family_id, token_sha256, device_label, user_agent, ip_summary,
                   last_active_at, expires_at, revoked_at, replaced_by_id, created_at, updated_at
            FROM auth_refresh_sessions
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @ResultMap("refreshSessionRowMap")
    RefreshSessionRow findById(@Param("id") UUID id);

    @Select("""
            SELECT EXISTS (
                SELECT 1
                FROM auth_refresh_sessions
                WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND user_id = #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND revoked_at IS NULL
                  AND expires_at > NOW()
            )
            """)
    boolean isActiveSession(@Param("id") UUID id, @Param("userId") UUID userId);

    @Select("""
            SELECT id, user_id, token_family_id, token_sha256, device_label, user_agent, ip_summary,
                   last_active_at, expires_at, revoked_at, replaced_by_id, created_at, updated_at
            FROM auth_refresh_sessions
            WHERE user_id = #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
              AND expires_at > NOW()
            ORDER BY last_active_at DESC
            """)
    @ResultMap("refreshSessionRowMap")
    List<RefreshSessionRow> findActiveByUser(@Param("userId") UUID userId);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = NOW(),
                replaced_by_id = #{replacedById, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int markReplaced(@Param("id") UUID id, @Param("replacedById") UUID replacedById);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE token_family_id = #{tokenFamilyId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int revokeFamily(@Param("tokenFamilyId") UUID tokenFamilyId);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND user_id = #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
            """)
    int revokeByIdAndUser(@Param("id") UUID id, @Param("userId") UUID userId);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
            """)
    int revokeById(@Param("id") UUID id);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE user_id = #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
              AND id <> #{keepSessionId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int revokeAllOtherByUser(@Param("userId") UUID userId, @Param("keepSessionId") UUID keepSessionId);

    @Update("""
            UPDATE auth_refresh_sessions
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE user_id = #{userId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
            """)
    int revokeAllByUser(@Param("userId") UUID userId);
}
