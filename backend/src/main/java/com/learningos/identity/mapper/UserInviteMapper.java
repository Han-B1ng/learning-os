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
public interface UserInviteMapper {

    class InviteRow {
        private UUID id;
        private String code;
        private UUID createdBy;
        private String createdByEmail;
        private String createdByName;
        private String note;
        private int maxUses;
        private int usedCount;
        private Instant expiresAt;
        private Instant revokedAt;
        private Instant createdAt;
        private Instant updatedAt;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public UUID getCreatedBy() {
            return createdBy;
        }

        public void setCreatedBy(UUID createdBy) {
            this.createdBy = createdBy;
        }

        public String getCreatedByEmail() {
            return createdByEmail;
        }

        public void setCreatedByEmail(String createdByEmail) {
            this.createdByEmail = createdByEmail;
        }

        public String getCreatedByName() {
            return createdByName;
        }

        public void setCreatedByName(String createdByName) {
            this.createdByName = createdByName;
        }

        public String getNote() {
            return note;
        }

        public void setNote(String note) {
            this.note = note;
        }

        public int getMaxUses() {
            return maxUses;
        }

        public void setMaxUses(int maxUses) {
            this.maxUses = maxUses;
        }

        public int getUsedCount() {
            return usedCount;
        }

        public void setUsedCount(int usedCount) {
            this.usedCount = usedCount;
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
            INSERT INTO user_invites (
                id, code, created_by, note, max_uses, used_count, expires_at, created_at, updated_at
            )
            VALUES (
                #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{code},
                #{createdBy, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{note},
                #{maxUses},
                0,
                #{expiresAt},
                NOW(),
                NOW()
            )
            """)
    int insert(
            @Param("id") UUID id,
            @Param("code") String code,
            @Param("createdBy") UUID createdBy,
            @Param("note") String note,
            @Param("maxUses") int maxUses,
            @Param("expiresAt") Instant expiresAt
    );

    @Select("""
            SELECT i.id, i.code, i.created_by, u.email AS created_by_email, u.display_name AS created_by_name,
                   i.note, i.max_uses, i.used_count, i.expires_at, i.revoked_at, i.created_at, i.updated_at
            FROM user_invites i
            JOIN users u ON u.id = i.created_by
            ORDER BY i.created_at DESC
            """)
    @Results(id = "inviteRowMap", value = {
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "code", property = "code"),
            @Result(column = "created_by", property = "createdBy", typeHandler = UuidTypeHandler.class),
            @Result(column = "created_by_email", property = "createdByEmail"),
            @Result(column = "created_by_name", property = "createdByName"),
            @Result(column = "note", property = "note"),
            @Result(column = "max_uses", property = "maxUses"),
            @Result(column = "used_count", property = "usedCount"),
            @Result(column = "expires_at", property = "expiresAt"),
            @Result(column = "revoked_at", property = "revokedAt"),
            @Result(column = "created_at", property = "createdAt"),
            @Result(column = "updated_at", property = "updatedAt")
    })
    List<InviteRow> listAllWithCreator();

    @Select("""
            SELECT i.id, i.code, i.created_by, u.email AS created_by_email, u.display_name AS created_by_name,
                   i.note, i.max_uses, i.used_count, i.expires_at, i.revoked_at, i.created_at, i.updated_at
            FROM user_invites i
            JOIN users u ON u.id = i.created_by
            WHERE i.id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @ResultMap("inviteRowMap")
    InviteRow findById(@Param("id") UUID id);

    @Update("""
            UPDATE user_invites
            SET used_count = used_count + 1,
                updated_at = NOW()
            WHERE code = #{code}
              AND revoked_at IS NULL
              AND (expires_at IS NULL OR expires_at > NOW())
              AND used_count < max_uses
            """)
    int consumeInviteAtomic(@Param("code") String code);

    @Update("""
            UPDATE user_invites
            SET revoked_at = COALESCE(revoked_at, NOW()),
                updated_at = NOW()
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND revoked_at IS NULL
            """)
    int revokeById(@Param("id") UUID id);
}
