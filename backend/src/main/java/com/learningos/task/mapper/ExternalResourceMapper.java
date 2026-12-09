package com.learningos.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.task.entity.ExternalResourceEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface ExternalResourceMapper extends BaseMapper<ExternalResourceEntity> {

    @Select("""
            <script>
            SELECT id, workspace_id, node_id, task_id, title, url, resource_type, sort, created_at, updated_at
            FROM external_resources
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              <if test="nodeId != null">
                AND node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="taskId != null">
                AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
            ORDER BY sort ASC, created_at ASC, id ASC
            </script>
            """)
    List<ExternalResourceEntity> findByWorkspace(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("taskId") UUID taskId
    );

    @Select("""
            SELECT id, workspace_id, node_id, task_id, title, url, resource_type, sort, created_at, updated_at
            FROM external_resources
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    ExternalResourceEntity findByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Delete("""
            DELETE FROM external_resources
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);
}
