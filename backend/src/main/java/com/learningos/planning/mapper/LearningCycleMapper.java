package com.learningos.planning.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.planning.entity.LearningCycleEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface LearningCycleMapper extends BaseMapper<LearningCycleEntity> {

    class CycleTaskLinkRow {
        private UUID cycleId;
        private UUID taskId;

        public UUID getCycleId() {
            return cycleId;
        }

        public void setCycleId(UUID cycleId) {
            this.cycleId = cycleId;
        }

        public UUID getTaskId() {
            return taskId;
        }

        public void setTaskId(UUID taskId) {
            this.taskId = taskId;
        }
    }

    @Select("""
            SELECT id, workspace_id, name, goal, start_date, end_date, status, version, created_at, updated_at
            FROM learning_cycles
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY CASE status WHEN 'active' THEN 0 WHEN 'upcoming' THEN 1 ELSE 2 END ASC,
                     start_date DESC, created_at DESC
            """)
    List<LearningCycleEntity> findByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, name, goal, start_date, end_date, status, version, created_at, updated_at
            FROM learning_cycles
            WHERE id = #{cycleId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    LearningCycleEntity findByIdAndWorkspace(@Param("cycleId") UUID cycleId, @Param("workspaceId") UUID workspaceId);

    @Insert("""
            INSERT INTO cycle_tasks (workspace_id, cycle_id, task_id, added_at)
            VALUES (
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{cycleId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{addedAt}
            )
            ON CONFLICT (workspace_id, cycle_id, task_id) DO NOTHING
            """)
    int insertCycleTaskIgnoreConflict(
            @Param("workspaceId") UUID workspaceId,
            @Param("cycleId") UUID cycleId,
            @Param("taskId") UUID taskId,
            @Param("addedAt") Instant addedAt
    );

    @Delete("""
            DELETE FROM cycle_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND cycle_id = #{cycleId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteCycleTask(
            @Param("workspaceId") UUID workspaceId,
            @Param("cycleId") UUID cycleId,
            @Param("taskId") UUID taskId
    );

    @Select("""
            SELECT task_id
            FROM cycle_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND cycle_id = #{cycleId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY added_at ASC, task_id ASC
            """)
    List<UUID> findTaskIdsByCycleId(@Param("workspaceId") UUID workspaceId, @Param("cycleId") UUID cycleId);

    @Select("""
            SELECT cycle_id, task_id
            FROM cycle_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY added_at ASC, task_id ASC
            """)
    List<CycleTaskLinkRow> findAllLinksByWorkspace(@Param("workspaceId") UUID workspaceId);
}
