package com.learningos.planning.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.planning.entity.LearningMilestoneEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface LearningMilestoneMapper extends BaseMapper<LearningMilestoneEntity> {

    class MilestoneTaskLinkRow {
        private UUID milestoneId;
        private UUID taskId;

        public UUID getMilestoneId() {
            return milestoneId;
        }

        public void setMilestoneId(UUID milestoneId) {
            this.milestoneId = milestoneId;
        }

        public UUID getTaskId() {
            return taskId;
        }

        public void setTaskId(UUID taskId) {
            this.taskId = taskId;
        }
    }

    @Select("""
            SELECT id, workspace_id, name, description, target_date, completed_at, sort, version, created_at, updated_at
            FROM learning_milestones
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, target_date ASC NULLS LAST, created_at ASC
            """)
    List<LearningMilestoneEntity> findByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, name, description, target_date, completed_at, sort, version, created_at, updated_at
            FROM learning_milestones
            WHERE id = #{milestoneId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    LearningMilestoneEntity findByIdAndWorkspace(
            @Param("milestoneId") UUID milestoneId,
            @Param("workspaceId") UUID workspaceId
    );

    @Insert("""
            INSERT INTO milestone_tasks (workspace_id, milestone_id, task_id, added_at)
            VALUES (
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{milestoneId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{addedAt}
            )
            ON CONFLICT (workspace_id, milestone_id, task_id) DO NOTHING
            """)
    int insertMilestoneTaskIgnoreConflict(
            @Param("workspaceId") UUID workspaceId,
            @Param("milestoneId") UUID milestoneId,
            @Param("taskId") UUID taskId,
            @Param("addedAt") Instant addedAt
    );

    @Delete("""
            DELETE FROM milestone_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND milestone_id = #{milestoneId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteMilestoneTask(
            @Param("workspaceId") UUID workspaceId,
            @Param("milestoneId") UUID milestoneId,
            @Param("taskId") UUID taskId
    );

    @Select("""
            SELECT task_id
            FROM milestone_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND milestone_id = #{milestoneId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY added_at ASC, task_id ASC
            """)
    List<UUID> findTaskIdsByMilestoneId(@Param("workspaceId") UUID workspaceId, @Param("milestoneId") UUID milestoneId);

    @Select("""
            SELECT milestone_id, task_id
            FROM milestone_tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY added_at ASC, task_id ASC
            """)
    List<MilestoneTaskLinkRow> findAllLinksByWorkspace(@Param("workspaceId") UUID workspaceId);
}
