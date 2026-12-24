package com.learningos.planning.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.planning.entity.ReviewRecordEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Mapper
public interface ReviewRecordMapper extends BaseMapper<ReviewRecordEntity> {

    @Select("""
            <script>
            SELECT r.id, r.workspace_id, r.node_id, r.task_id, r.reviewer_user_id, r.outcome, r.note, r.next_review_date, r.reviewed_at, r.created_at, r.updated_at,
                   u.display_name AS reviewer_display_name
            FROM review_records r
            LEFT JOIN users u ON u.id = r.reviewer_user_id
            WHERE r.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              <if test="nodeId != null">
                AND r.node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="taskId != null">
                AND r.task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="dueBefore != null">
                AND r.next_review_date IS NOT NULL
                AND r.next_review_date &lt;= #{dueBefore}
              </if>
            ORDER BY
              <choose>
                <when test="dueBefore != null">
                  r.next_review_date ASC, r.reviewed_at DESC
                </when>
                <otherwise>
                  r.reviewed_at DESC, r.created_at DESC
                </otherwise>
              </choose>
            <if test="limit != null">LIMIT #{limit}</if>
            </script>
            """)
    List<ReviewRecordEntity> findFiltered(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("taskId") UUID taskId,
            @Param("dueBefore") LocalDate dueBefore,
            @Param("limit") Integer limit
    );

    @Select("""
            SELECT id, workspace_id, node_id, task_id, reviewer_user_id, outcome, note, next_review_date, reviewed_at, created_at, updated_at
            FROM review_records
            WHERE id = #{reviewId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    ReviewRecordEntity findByIdAndWorkspace(
            @Param("reviewId") UUID reviewId,
            @Param("workspaceId") UUID workspaceId
    );

    @Select("""
            <script>
            SELECT outcome
            FROM review_records
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              <if test="nodeId != null">
                AND node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="taskId != null">
                AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
            ORDER BY reviewed_at DESC, created_at DESC, id DESC
            LIMIT 10
            </script>
            """)
    List<String> findRecentOutcomesForTarget(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("taskId") UUID taskId
    );

    @Select("""
            SELECT id, workspace_id, node_id, task_id, reviewer_user_id, outcome, note, next_review_date, reviewed_at, created_at, updated_at
            FROM review_records
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY reviewed_at DESC, created_at DESC, id DESC
            """)
    List<ReviewRecordEntity> findAllByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);
}
