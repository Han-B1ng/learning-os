package com.learningos.identity.mapper;

import com.learningos.common.mybatis.UuidTypeHandler;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface UserMapper {

    class UserRow {
        private UUID id;
        private String email;
        private String displayName;
        private String passwordHash;
        private String systemRole;
        private String status;
        private long tokenVersion;
        private Instant lastLoginAt;
        private Instant passwordChangedAt;
        private Instant createdAt;
        private Instant updatedAt;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public String getPasswordHash() {
            return passwordHash;
        }

        public void setPasswordHash(String passwordHash) {
            this.passwordHash = passwordHash;
        }

        public String getSystemRole() {
            return systemRole;
        }

        public void setSystemRole(String systemRole) {
            this.systemRole = systemRole;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public long getTokenVersion() {
            return tokenVersion;
        }

        public void setTokenVersion(long tokenVersion) {
            this.tokenVersion = tokenVersion;
        }

        public Instant getLastLoginAt() {
            return lastLoginAt;
        }

        public void setLastLoginAt(Instant lastLoginAt) {
            this.lastLoginAt = lastLoginAt;
        }

        public Instant getPasswordChangedAt() {
            return passwordChangedAt;
        }

        public void setPasswordChangedAt(Instant passwordChangedAt) {
            this.passwordChangedAt = passwordChangedAt;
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
            INSERT INTO users (id, email, display_name, created_at, updated_at)
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{email},
                #{displayName},
                NOW(),
                NOW()
            )
            ON CONFLICT (id) DO NOTHING
            """)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("email") String email,
            @Param("displayName") String displayName
    );

    @Insert("""
            INSERT INTO users (
                id, email, display_name, password_hash, system_role, status, token_version, created_at, updated_at
            )
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{email},
                #{displayName},
                #{passwordHash},
                #{systemRole},
                #{status},
                0,
                NOW(),
                NOW()
            )
            """)
    int insertUser(
            @Param("id") UUID id,
            @Param("email") String email,
            @Param("displayName") String displayName,
            @Param("passwordHash") String passwordHash,
            @Param("systemRole") String systemRole,
            @Param("status") String status
    );

    @Insert("""
            INSERT INTO users (
                id, email, display_name, password_hash, system_role, status, token_version, created_at, updated_at
            )
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{email},
                #{displayName},
                #{passwordHash},
                'admin',
                'active',
                0,
                NOW(),
                NOW()
            )
            ON CONFLICT (id) DO UPDATE SET
                system_role = 'admin',
                status = 'active',
                password_hash = COALESCE(users.password_hash, EXCLUDED.password_hash),
                updated_at = NOW()
            """)
    int upsertBootstrapAdmin(
            @Param("id") UUID id,
            @Param("email") String email,
            @Param("displayName") String displayName,
            @Param("passwordHash") String passwordHash
    );

    @Select("""
            SELECT id, email, display_name, password_hash, system_role, status, token_version,
                   last_login_at, password_changed_at, created_at, updated_at
            FROM users
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results(id = "userRowMap", value = {
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "email", property = "email"),
            @Result(column = "display_name", property = "displayName"),
            @Result(column = "password_hash", property = "passwordHash"),
            @Result(column = "system_role", property = "systemRole"),
            @Result(column = "status", property = "status"),
            @Result(column = "token_version", property = "tokenVersion"),
            @Result(column = "last_login_at", property = "lastLoginAt"),
            @Result(column = "password_changed_at", property = "passwordChangedAt"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt")
    })
    UserRow findById(@Param("id") UUID id);

    @Select("""
            SELECT id, email, display_name, password_hash, system_role, status, token_version,
                   last_login_at, password_changed_at, created_at, updated_at
            FROM users
            WHERE LOWER(email) = LOWER(#{email})
            LIMIT 1
            """)
    @org.apache.ibatis.annotations.ResultMap("userRowMap")
    UserRow findByEmailIgnoreCase(@Param("email") String email);

    @Select("""
            SELECT id, email, display_name, password_hash, system_role, status, token_version,
                   last_login_at, password_changed_at, created_at, updated_at
            FROM users
            WHERE system_role = 'admin' AND status = 'active'
            ORDER BY created_at ASC
            LIMIT 1
            """)
    @org.apache.ibatis.annotations.ResultMap("userRowMap")
    UserRow findFirstActiveAdmin();

    @Select("""
            SELECT id, email, display_name, password_hash, system_role, status, token_version,
                   last_login_at, password_changed_at, created_at, updated_at
            FROM users
            ORDER BY created_at ASC
            """)
    @org.apache.ibatis.annotations.ResultMap("userRowMap")
    List<UserRow> listAllUsers();

    @Update("""
            UPDATE users
            SET display_name = #{displayName},
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updateDisplayName(@Param("id") UUID id, @Param("displayName") String displayName);

    @Update("""
            UPDATE users
            SET password_hash = #{passwordHash},
                password_changed_at = NOW(),
                token_version = token_version + 1,
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updatePasswordAndBumpVersion(@Param("id") UUID id, @Param("passwordHash") String passwordHash);

    @Update("""
            UPDATE users
            SET last_login_at = NOW(),
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updateLastLoginAt(@Param("id") UUID id);

    @Update("""
            UPDATE users
            SET status = #{status},
                token_version = CASE WHEN #{status} = 'disabled' THEN token_version + 1 ELSE token_version END,
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updateStatus(@Param("id") UUID id, @Param("status") String status);
}
