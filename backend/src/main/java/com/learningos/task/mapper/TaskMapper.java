package com.learningos.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.task.entity.TaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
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

    @Select("""
            SELECT id, workspace_id, node_id, parent_task_id, title, description, status_id,
                   sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    TaskEntity findActiveByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, node_id, parent_task_id, title, description, status_id,
                   sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    List<TaskEntity> findActiveSubtasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId
    );

    @Select("""
            SELECT COUNT(*)
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    long countActiveSubtasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId
    );

    @Select("""
            <script>
            SELECT id, workspace_id, node_id, parent_task_id, title, description, status_id,
                   sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              <if test="nodeId != null">
                AND node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="nodeId == null and !includeInbox">
                AND node_id IS NOT NULL
              </if>
              <if test="statusId != null">
                AND status_id = #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
            ORDER BY sort ASC, created_at ASC, id ASC
            </script>
            """)
    List<TaskEntity> findActiveTasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("statusId") UUID statusId,
            @Param("includeInbox") boolean includeInbox
    );

    @Update("""
            UPDATE tasks
            SET node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                status_id = #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int organizeTaskAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("parentTaskId") UUID parentTaskId,
            @Param("statusId") UUID statusId,
            @Param("expectedVersion") long expectedVersion,
            @Param("updatedAt") Instant updatedAt
    );

    @Update("""
            UPDATE tasks
            SET node_id = #{newNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    int updateSubtasksNodeId(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId,
            @Param("newNodeId") UUID newNodeId,
            @Param("updatedAt") Instant updatedAt
    );
}
