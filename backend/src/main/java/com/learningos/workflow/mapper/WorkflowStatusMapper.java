package com.learningos.workflow.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.workflow.entity.WorkflowStatusEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface WorkflowStatusMapper extends BaseMapper<WorkflowStatusEntity> {

    @Select("""
            SELECT id, workspace_id, scope_node_id, name, color, category, sort, is_default, created_at, updated_at
            FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND scope_node_id IS NULL
            ORDER BY sort ASC, id ASC
            """)
    List<WorkflowStatusEntity> findWorkspaceDefaultOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, scope_node_id, name, color, category, sort, is_default, created_at, updated_at
            FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY scope_node_id NULLS FIRST, sort ASC, id ASC
            """)
    List<WorkflowStatusEntity> findAllByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, scope_node_id, name, color, category, sort, is_default, created_at, updated_at
            FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND scope_node_id = #{scopeNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, id ASC
            """)
    List<WorkflowStatusEntity> findByWorkspaceAndScopeOrdered(
            @Param("workspaceId") UUID workspaceId,
            @Param("scopeNodeId") UUID scopeNodeId
    );

    @Select("""
            SELECT DISTINCT scope_node_id
            FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND scope_node_id IS NOT NULL
            """)
    List<UUID> findDistinctScopeNodeIds(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, scope_node_id, name, color, category, sort, is_default, created_at, updated_at
            FROM workflow_statuses
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    WorkflowStatusEntity findByIdAndWorkspace(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Update("""
            UPDATE workflow_statuses
            SET name = #{name},
                color = #{color},
                sort = #{sort},
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updateNameColorSort(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("name") String name,
            @Param("color") String color,
            @Param("sort") int sort,
            @Param("updatedAt") Instant updatedAt
    );

    @Delete("""
            DELETE FROM workflow_statuses
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND scope_node_id = #{scopeNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteByWorkspaceAndScopeNode(
            @Param("workspaceId") UUID workspaceId,
            @Param("scopeNodeId") UUID scopeNodeId
    );
}
