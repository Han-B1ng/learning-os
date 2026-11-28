package com.learningos.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.workflow.entity.WorkflowStatusEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface WorkflowStatusMapper extends BaseMapper<WorkflowStatusEntity> {

    @Select("""
            SELECT id, workspace_id, name, color, category, sort, is_default, created_at, updated_at
            FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, id ASC
            """)
    List<WorkflowStatusEntity> findByWorkspaceIdOrdered(@Param("workspaceId") UUID workspaceId);
}
