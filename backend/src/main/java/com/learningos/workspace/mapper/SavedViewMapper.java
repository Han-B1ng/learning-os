package com.learningos.workspace.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.common.mybatis.JsonbTypeHandler;
import com.learningos.common.mybatis.UuidTypeHandler;
import com.learningos.workspace.entity.SavedViewEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface SavedViewMapper extends BaseMapper<SavedViewEntity> {

    @Select("""
            SELECT id, workspace_id, name, icon, filter_config, display_config, sort, created_at, updated_at
            FROM saved_views
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "filter_config", property = "filterConfig", typeHandler = JsonbTypeHandler.class),
            @Result(column = "display_config", property = "displayConfig", typeHandler = JsonbTypeHandler.class)
    })
    List<SavedViewEntity> findByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, name, icon, filter_config, display_config, sort, created_at, updated_at
            FROM saved_views
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    @Results({
            @Result(column = "id", property = "id", typeHandler = UuidTypeHandler.class),
            @Result(column = "workspace_id", property = "workspaceId", typeHandler = UuidTypeHandler.class),
            @Result(column = "filter_config", property = "filterConfig", typeHandler = JsonbTypeHandler.class),
            @Result(column = "display_config", property = "displayConfig", typeHandler = JsonbTypeHandler.class)
    })
    SavedViewEntity findByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Delete("""
            DELETE FROM saved_views
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);
}
