package com.learningos.activity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.activity.entity.ActivityLogEntity;
import com.learningos.common.mybatis.JsonbTypeHandler;
import com.learningos.common.mybatis.UuidTypeHandler;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface ActivityLogMapper extends BaseMapper<ActivityLogEntity> {

    @Select("""
            <script>
            SELECT id, workspace_id, actor_user_id, ai_connection_id, actor_type, source, action,
                   entity_type, entity_id, summary, created_at
            FROM activity_logs
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              <if test="entityType != null">
                AND entity_type = #{entityType}
              </if>
              <if test="entityId != null">
                AND entity_id = #{entityId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="cursorCreatedAt != null and cursorId != null">
                AND (
                    created_at &lt; #{cursorCreatedAt}
                    OR (created_at = #{cursorCreatedAt} AND id &lt; #{cursorId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler})
                )
              </if>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit}
            </script>
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "actor_user_id", property = "actorUserId", typeHandler = UuidTypeHandler.class),
            @Result(column = "ai_connection_id", property = "aiConnectionId", typeHandler = UuidTypeHandler.class),
            @Result(column = "entity_id", property = "entityId", typeHandler = UuidTypeHandler.class),
            @Result(column = "summary", property = "summary", typeHandler = JsonbTypeHandler.class)
    })
    List<ActivityLogEntity> findPageByWorkspace(
            @Param("workspaceId") UUID workspaceId,
            @Param("entityType") String entityType,
            @Param("entityId") UUID entityId,
            @Param("cursorCreatedAt") Instant cursorCreatedAt,
            @Param("cursorId") UUID cursorId,
            @Param("limit") int limit
    );
}
