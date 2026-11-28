package com.learningos.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.task.entity.TaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface TaskMapper extends BaseMapper<TaskEntity> {

    @Select("""
            SELECT id, workspace_id, node_id, parent_task_id, title, description, status_id,
                   sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND node_id IS NULL
              AND deleted_at IS NULL
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    List<TaskEntity> findActiveInboxByWorkspace(@Param("workspaceId") UUID workspaceId);
}
