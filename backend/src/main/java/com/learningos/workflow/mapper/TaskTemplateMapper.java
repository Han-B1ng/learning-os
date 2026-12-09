package com.learningos.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.common.mybatis.JsonbStringListTypeHandler;
import com.learningos.common.mybatis.UuidTypeHandler;
import com.learningos.workflow.entity.TaskTemplateEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface TaskTemplateMapper extends BaseMapper<TaskTemplateEntity> {

    @Select("""
            SELECT id, workspace_id, node_id, name, description_template, default_priority, subtask_titles, sort, created_at, updated_at
            FROM task_templates
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "node_id", property = "nodeId", typeHandler = UuidTypeHandler.class),
            @Result(column = "subtask_titles", property = "subtaskTitles", typeHandler = JsonbStringListTypeHandler.class)
    })
    List<TaskTemplateEntity> findByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            <script>
            SELECT id, workspace_id, node_id, name, description_template, default_priority, subtask_titles, sort, created_at, updated_at
            FROM task_templates
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND (
                  node_id IS NULL
                  <if test="ancestorNodeIds != null and !ancestorNodeIds.isEmpty()">
                      OR node_id IN
                      <foreach item="nid" collection="ancestorNodeIds" open="(" separator="," close=")">
                          #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                      </foreach>
                  </if>
              )
            ORDER BY sort ASC, created_at ASC, id ASC
            </script>
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "node_id", property = "nodeId", typeHandler = UuidTypeHandler.class),
            @Result(column = "subtask_titles", property = "subtaskTitles", typeHandler = JsonbStringListTypeHandler.class)
    })
    List<TaskTemplateEntity> findByWorkspaceAndAncestorsOrGlobal(
            @Param("workspaceId") UUID workspaceId,
            @Param("ancestorNodeIds") List<UUID> ancestorNodeIds
    );

    @Select("""
            SELECT id, workspace_id, node_id, name, description_template, default_priority, subtask_titles, sort, created_at, updated_at
            FROM task_templates
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "node_id", property = "nodeId", typeHandler = UuidTypeHandler.class),
            @Result(column = "subtask_titles", property = "subtaskTitles", typeHandler = JsonbStringListTypeHandler.class)
    })
    TaskTemplateEntity findByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Delete("""
            DELETE FROM task_templates
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);
}
