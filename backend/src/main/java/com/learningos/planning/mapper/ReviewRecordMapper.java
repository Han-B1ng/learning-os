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
            SELECT id, workspace_id, node_id, task_id, outcome, note, next_review_date, reviewed_at, created_at, updated_at
            FROM review_records
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              <if test="nodeId != null">
                AND node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="taskId != null">
                AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="dueBefore != null">
                AND next_review_date IS NOT NULL
                AND next_review_date &lt;= #{dueBefore}
              </if>
            ORDER BY
              <choose>
                <when test="dueBefore != null">
                  next_review_date ASC, reviewed_at DESC
                </when>
                <otherwise>
                  reviewed_at DESC, created_at DESC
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
            SELECT id, workspace_id, node_id, task_id, outcome, note, next_review_date, reviewed_at, created_at, updated_at
            FROM review_records
            WHERE id = #{reviewId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    ReviewRecordEntity findByIdAndWorkspace(
            @Param("reviewId") UUID reviewId,
            @Param("workspaceId") UUID workspaceId
    );
}
