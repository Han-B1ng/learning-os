package com.learningos.task.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface TaskDependencyMapper {

    class TaskBriefRow {
        private UUID id;
        private String issuePrefix;
        private long taskNumber;
        private String title;
        private UUID statusId;
        private String statusCategory;

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getIssuePrefix() {
            return issuePrefix;
        }

        public void setIssuePrefix(String issuePrefix) {
            this.issuePrefix = issuePrefix;
        }

        public long getTaskNumber() {
            return taskNumber;
        }

        public void setTaskNumber(long taskNumber) {
            this.taskNumber = taskNumber;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public UUID getStatusId() {
            return statusId;
        }

        public void setStatusId(UUID statusId) {
            this.statusId = statusId;
        }

        public String getStatusCategory() {
            return statusCategory;
        }

        public void setStatusCategory(String statusCategory) {
            this.statusCategory = statusCategory;
        }
    }

    @Select("SELECT pg_advisory_xact_lock(#{lockKey})")
    Object acquireWorkspaceDependencyLock(@Param("lockKey") long lockKey);

    /**
     * Checks whether {@code targetTaskId} is reachable from {@code startTaskId} along directed
     * blocker -> blocked edges within the workspace. Used before inserting (blocker -> blocked)
     * by testing if {@code blocker} is already reachable from {@code blocked}.
     */
    @Select("""
            WITH RECURSIVE reach AS (
                SELECT blocked_task_id AS task_id
                FROM task_dependencies
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND blocker_task_id = #{startTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                UNION
                SELECT td.blocked_task_id AS task_id
                FROM task_dependencies td
                INNER JOIN reach r ON td.blocker_task_id = r.task_id
                WHERE td.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            )
            SELECT EXISTS (
                SELECT 1 FROM reach
                WHERE task_id = #{targetTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            )
            """)
    boolean isReachable(
            @Param("workspaceId") UUID workspaceId,
            @Param("startTaskId") UUID startTaskId,
            @Param("targetTaskId") UUID targetTaskId
    );

    @Insert("""
            INSERT INTO task_dependencies (workspace_id, blocker_task_id, blocked_task_id, created_at)
            VALUES (
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{blockerTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{blockedTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{createdAt}
            )
            ON CONFLICT DO NOTHING
            """)
    int insertDependency(
            @Param("workspaceId") UUID workspaceId,
            @Param("blockerTaskId") UUID blockerTaskId,
            @Param("blockedTaskId") UUID blockedTaskId,
            @Param("createdAt") Instant createdAt
    );

    @Delete("""
            DELETE FROM task_dependencies
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND blocker_task_id = #{blockerTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND blocked_task_id = #{blockedTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteDependency(
            @Param("workspaceId") UUID workspaceId,
            @Param("blockerTaskId") UUID blockerTaskId,
            @Param("blockedTaskId") UUID blockedTaskId
    );

    @Select("""
            SELECT t.id, w.issue_prefix, t.task_number, t.title, t.status_id, ws.category AS status_category
            FROM task_dependencies td
            INNER JOIN tasks t ON t.workspace_id = td.workspace_id AND t.id = td.blocker_task_id AND t.deleted_at IS NULL
            INNER JOIN workspaces w ON w.id = t.workspace_id
            INNER JOIN workflow_statuses ws ON ws.workspace_id = t.workspace_id AND ws.id = t.status_id
            WHERE td.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND td.blocked_task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY t.task_number ASC
            """)
    List<TaskBriefRow> findBlockedBy(@Param("workspaceId") UUID workspaceId, @Param("taskId") UUID taskId);

    @Select("""
            SELECT t.id, w.issue_prefix, t.task_number, t.title, t.status_id, ws.category AS status_category
            FROM task_dependencies td
            INNER JOIN tasks t ON t.workspace_id = td.workspace_id AND t.id = td.blocked_task_id AND t.deleted_at IS NULL
            INNER JOIN workspaces w ON w.id = t.workspace_id
            INNER JOIN workflow_statuses ws ON ws.workspace_id = t.workspace_id AND ws.id = t.status_id
            WHERE td.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND td.blocker_task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY t.task_number ASC
            """)
    List<TaskBriefRow> findBlocking(@Param("workspaceId") UUID workspaceId, @Param("taskId") UUID taskId);
}
