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
            SELECT id, workspace_id, name, description_template, default_priority, subtask_titles, sort, created_at, updated_at
            FROM task_templates
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "subtask_titles", property = "subtaskTitles", typeHandler = JsonbStringListTypeHandler.class)
    })
    List<TaskTemplateEntity> findByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, name, description_template, default_priority, subtask_titles, sort, created_at, updated_at
            FROM task_templates
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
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
