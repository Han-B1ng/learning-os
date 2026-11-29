package com.learningos.mcp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.common.mybatis.JsonbStringListTypeHandler;
import com.learningos.common.mybatis.UuidTypeHandler;
import com.learningos.mcp.entity.AiConnectionEntity;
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
public interface AiConnectionMapper extends BaseMapper<AiConnectionEntity> {

    @Insert("""
            INSERT INTO ai_connection_workspaces (connection_id, workspace_id)
            VALUES (
                #{connectionId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            )
            """)
    int insertWorkspaceScope(@Param("connectionId") UUID connectionId, @Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT workspace_id
            FROM ai_connection_workspaces
            WHERE connection_id = #{connectionId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY workspace_id ASC
            """)
    List<UUID> findWorkspaceIds(@Param("connectionId") UUID connectionId);

    @Select("""
            SELECT id, owner_user_id, name, provider, token_prefix, token_sha256,
                   permissions, last_used_at, expires_at, revoked_at, created_at, updated_at
            FROM ai_connections
            WHERE owner_user_id = #{ownerUserId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY created_at DESC, id DESC
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "owner_user_id", property = "ownerUserId", typeHandler = UuidTypeHandler.class),
            @Result(column = "permissions", property = "permissions", typeHandler = JsonbStringListTypeHandler.class)
    })
    List<AiConnectionEntity> findByOwnerOrdered(@Param("ownerUserId") UUID ownerUserId);

    @Select("""
            SELECT id, owner_user_id, name, provider, token_prefix, token_sha256,
                   permissions, last_used_at, expires_at, revoked_at, created_at, updated_at
            FROM ai_connections
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND owner_user_id = #{ownerUserId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "owner_user_id", property = "ownerUserId", typeHandler = UuidTypeHandler.class),
            @Result(column = "permissions", property = "permissions", typeHandler = JsonbStringListTypeHandler.class)
    })
    AiConnectionEntity findByIdAndOwner(@Param("id") UUID id, @Param("ownerUserId") UUID ownerUserId);

    @Select("""
            SELECT id, owner_user_id, name, provider, token_prefix, token_sha256,
                   permissions, last_used_at, expires_at, revoked_at, created_at, updated_at
            FROM ai_connections
            WHERE token_sha256 = #{tokenSha256}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "owner_user_id", property = "ownerUserId", typeHandler = UuidTypeHandler.class),
            @Result(column = "permissions", property = "permissions", typeHandler = JsonbStringListTypeHandler.class)
    })
    AiConnectionEntity findByTokenSha256(@Param("tokenSha256") String tokenSha256);

    @Update("""
            UPDATE ai_connections
            SET revoked_at = COALESCE(revoked_at, #{revokedAt}),
                updated_at = #{revokedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND owner_user_id = #{ownerUserId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int revokeIdempotent(
            @Param("id") UUID id,
            @Param("ownerUserId") UUID ownerUserId,
            @Param("revokedAt") Instant revokedAt
    );

    @Update("""
            UPDATE ai_connections
            SET last_used_at = #{usedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int touchLastUsedAt(@Param("id") UUID id, @Param("usedAt") Instant usedAt);
}
