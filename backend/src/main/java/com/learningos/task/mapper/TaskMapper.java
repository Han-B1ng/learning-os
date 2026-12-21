package com.learningos.task.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.task.entity.TaskEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Mapper
public interface TaskMapper extends BaseMapper<TaskEntity> {

    String TASK_VIEW_SELECT = """
            SELECT t.id, t.workspace_id, w.issue_prefix, t.task_number,
                   t.node_id, kn.name AS node_name, t.parent_task_id,
                   t.title, t.description, t.status_id, t.priority,
                   t.start_date, t.due_date, t.snoozed_until, t.assignee_user_id,
                   assignee.display_name AS assignee_display_name,
                   EXISTS (
                       SELECT 1
                       FROM task_dependencies td
                       INNER JOIN tasks bt
                         ON bt.workspace_id = td.workspace_id AND bt.id = td.blocker_task_id AND bt.deleted_at IS NULL
                       INNER JOIN workflow_statuses bws
                         ON bws.workspace_id = bt.workspace_id AND bws.id = bt.status_id
                       WHERE td.workspace_id = t.workspace_id
                         AND td.blocked_task_id = t.id
                         AND bws.category NOT IN ('done', 'canceled')
                   ) AS blocked,
                   t.sort, t.archived_at, t.deleted_at, t.version, t.created_at, t.updated_at
            FROM tasks t
            INNER JOIN workspaces w ON w.id = t.workspace_id
            LEFT JOIN users assignee ON assignee.id = t.assignee_user_id
            LEFT JOIN knowledge_nodes kn ON kn.workspace_id = t.workspace_id AND kn.id = t.node_id
            """;

    @Select(TASK_VIEW_SELECT + """
            WHERE t.id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    TaskViewRow findTaskViewById(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select(TASK_VIEW_SELECT + """
            WHERE t.id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
              AND t.archived_at IS NULL
            FOR SHARE OF t
            """)
    TaskViewRow findActiveTaskViewForShare(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select("<script>" + TASK_VIEW_SELECT + """
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.node_id IS NULL
              AND t.deleted_at IS NULL
              <if test="!includeSnoozed">
                AND (t.snoozed_until IS NULL OR t.snoozed_until &lt;= NOW())
              </if>
              <if test="priority != null and priority != ''">
                AND t.priority = #{priority}
              </if>
            ORDER BY t.sort ASC, t.created_at ASC, t.id ASC
            </script>
            """)
    List<TaskViewRow> findActiveInboxViews(
            @Param("workspaceId") UUID workspaceId,
            @Param("includeSnoozed") boolean includeSnoozed,
            @Param("priority") String priority
    );

    @Select(TASK_VIEW_SELECT + """
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
            ORDER BY t.sort ASC, t.created_at ASC, t.id ASC
            """)
    List<TaskViewRow> findActiveSubtaskViews(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId
    );

    @Select("""
            <script>
            <if test="nodeId != null and includeSubtree">
            WITH RECURSIVE subtree AS (
                SELECT id
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
                UNION ALL
                SELECT child.id
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NULL
            )
            </if>
            """ + TASK_VIEW_SELECT + """
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
              <if test="nodeId != null and includeSubtree">
                AND t.node_id IN (SELECT id FROM subtree)
                AND t.parent_task_id IS NULL
              </if>
              <if test="nodeId != null and !includeSubtree">
                AND t.node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="nodeId == null and !includeInbox">
                AND t.node_id IS NOT NULL
              </if>
              <if test="assigneeUserId != null">
                AND t.assignee_user_id = #{assigneeUserId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="statusId != null">
                AND t.status_id = #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </if>
              <if test="priority != null and priority != ''">
                AND t.priority = #{priority}
              </if>
              <if test="!includeSnoozed">
                AND (t.snoozed_until IS NULL OR t.snoozed_until &lt;= NOW())
              </if>
            ORDER BY t.sort ASC, t.created_at ASC, t.id ASC
            </script>
            """)
    List<TaskViewRow> findActiveTaskViews(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("includeSubtree") boolean includeSubtree,
            @Param("statusId") UUID statusId,
            @Param("priority") String priority,
            @Param("includeInbox") boolean includeInbox,
            @Param("includeSnoozed") boolean includeSnoozed,
            @Param("assigneeUserId") UUID assigneeUserId
    );

    @Select("""
            SELECT id, workspace_id, task_number, node_id, parent_task_id, title, description, status_id,
                   priority, start_date, due_date, snoozed_until, assignee_user_id, sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    TaskEntity findActiveByIdAndWorkspace(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, task_number, node_id, parent_task_id, title, description, status_id,
                   priority, start_date, due_date, snoozed_until, assignee_user_id, sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            FOR UPDATE
            """)
    TaskEntity findActiveByIdAndWorkspaceForUpdate(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, task_number, node_id, parent_task_id, title, description, status_id,
                   priority, start_date, due_date, snoozed_until, assignee_user_id, sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
            FOR UPDATE
            """)
    TaskEntity findTrashedByIdAndWorkspaceForUpdate(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, task_number, node_id, parent_task_id, title, description, status_id,
                   priority, start_date, due_date, snoozed_until, assignee_user_id, sort, archived_at, deleted_at, version, created_at, updated_at
            FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            FOR UPDATE
            """)
    TaskEntity findAnyByIdAndWorkspaceForUpdate(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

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
            SELECT COUNT(*)
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
            """)
    long countTrashedSubtasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId
    );

    @Update("""
            UPDATE tasks
            SET title = #{title},
                description = #{description},
                status_id = #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                priority = #{priority},
                start_date = #{startDate},
                due_date = #{dueDate},
                snoozed_until = #{snoozedUntil},
                assignee_user_id = #{assigneeUserId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                sort = #{sort},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int updateTaskFieldsAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("title") String title,
            @Param("description") String description,
            @Param("statusId") UUID statusId,
            @Param("priority") String priority,
            @Param("startDate") java.time.LocalDate startDate,
            @Param("dueDate") java.time.LocalDate dueDate,
            @Param("snoozedUntil") Instant snoozedUntil,
            @Param("assigneeUserId") UUID assigneeUserId,
            @Param("sort") int sort,
            @Param("expectedVersion") long expectedVersion,
            @Param("updatedAt") Instant updatedAt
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

    @Update("""
            UPDATE tasks
            SET archived_at = #{archivedAt},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int updateArchivedAtAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("archivedAt") Instant archivedAt,
            @Param("expectedVersion") long expectedVersion,
            @Param("updatedAt") Instant updatedAt
    );

    @Update("""
            UPDATE tasks
            SET deleted_at = #{deletedAt},
                version = version + 1,
                updated_at = #{deletedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int trashTaskAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("expectedVersion") long expectedVersion,
            @Param("deletedAt") Instant deletedAt
    );

    @Update("""
            UPDATE tasks
            SET deleted_at = #{deletedAt},
                version = version + 1,
                updated_at = #{deletedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    int trashSubtasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId,
            @Param("deletedAt") Instant deletedAt
    );

    @Update("""
            UPDATE tasks
            SET deleted_at = NULL,
                node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                version = version + 1,
                updated_at = #{restoredAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NOT NULL
            """)
    int restoreTaskAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("expectedVersion") long expectedVersion,
            @Param("restoredAt") Instant restoredAt
    );

    @Update("""
            UPDATE tasks
            SET deleted_at = NULL,
                node_id = #{targetNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                version = version + 1,
                updated_at = #{restoredAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
            """)
    int restoreTrashedSubtasks(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId,
            @Param("targetNodeId") UUID targetNodeId,
            @Param("restoredAt") Instant restoredAt
    );

    @Delete("""
            DELETE FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id = #{parentTaskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteSubtasksPermanent(
            @Param("workspaceId") UUID workspaceId,
            @Param("parentTaskId") UUID parentTaskId
    );

    @Delete("""
            DELETE FROM tasks
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteTaskPermanent(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Update("""
            <script>
            UPDATE tasks
            SET deleted_at = #{deletedAt},
                version = version + 1,
                updated_at = #{deletedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int trashActiveTasksInNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("deletedAt") Instant deletedAt
    );

    @Update("""
            <script>
            UPDATE tasks
            SET deleted_at = NULL,
                version = version + 1,
                updated_at = #{restoredAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int restoreTrashedTasksInNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("restoredAt") Instant restoredAt
    );

    @Delete("""
            <script>
            DELETE FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND parent_task_id IS NOT NULL
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int deleteSubtasksInNodesPermanent(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds
    );

    @Delete("""
            <script>
            DELETE FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int deleteTasksInNodesPermanent(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds
    );

    class TaskPlanningRow {
        private UUID id;
        private String issuePrefix;
        private long taskNumber;
        private String title;
        private UUID nodeId;
        private String nodeName;
        private String statusCategory;
        private String statusName;
        private String priority;
        private LocalDate startDate;
        private LocalDate dueDate;
        private Instant updatedAt;
        private Instant deletedAt;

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

        public UUID getNodeId() {
            return nodeId;
        }

        public void setNodeId(UUID nodeId) {
            this.nodeId = nodeId;
        }

        public String getNodeName() {
            return nodeName;
        }

        public void setNodeName(String nodeName) {
            this.nodeName = nodeName;
        }

        public String getStatusCategory() {
            return statusCategory;
        }

        public void setStatusCategory(String statusCategory) {
            this.statusCategory = statusCategory;
        }

        public String getStatusName() {
            return statusName;
        }

        public void setStatusName(String statusName) {
            this.statusName = statusName;
        }

        public String getPriority() {
            return priority;
        }

        public void setPriority(String priority) {
            this.priority = priority;
        }

        public LocalDate getStartDate() {
            return startDate;
        }

        public void setStartDate(LocalDate startDate) {
            this.startDate = startDate;
        }

        public LocalDate getDueDate() {
            return dueDate;
        }

        public void setDueDate(LocalDate dueDate) {
            this.dueDate = dueDate;
        }

        public Instant getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(Instant updatedAt) {
            this.updatedAt = updatedAt;
        }

        public Instant getDeletedAt() {
            return deletedAt;
        }

        public void setDeletedAt(Instant deletedAt) {
            this.deletedAt = deletedAt;
        }
    }

    @Select("""
            SELECT t.id, w.issue_prefix, t.task_number, t.title,
                   t.node_id, kn.name AS node_name,
                   ws.category AS status_category, ws.name AS status_name,
                   t.priority, t.start_date, t.due_date, t.updated_at, t.deleted_at
            FROM tasks t
            INNER JOIN workspaces w ON w.id = t.workspace_id
            INNER JOIN workflow_statuses ws ON ws.workspace_id = t.workspace_id AND ws.id = t.status_id
            LEFT JOIN knowledge_nodes kn ON kn.workspace_id = t.workspace_id AND kn.id = t.node_id
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
            """)
    TaskPlanningRow findActivePlanningRowById(@Param("workspaceId") UUID workspaceId, @Param("taskId") UUID taskId);

    @Select("""
            <script>
            SELECT t.id, w.issue_prefix, t.task_number, t.title,
                   t.node_id, kn.name AS node_name,
                   ws.category AS status_category, ws.name AS status_name,
                   t.priority, t.start_date, t.due_date, t.updated_at, t.deleted_at
            FROM tasks t
            INNER JOIN workspaces w ON w.id = t.workspace_id
            INNER JOIN workflow_statuses ws ON ws.workspace_id = t.workspace_id AND ws.id = t.status_id
            LEFT JOIN knowledge_nodes kn ON kn.workspace_id = t.workspace_id AND kn.id = t.node_id
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
              AND t.id IN
              <foreach item="tid" collection="taskIds" open="(" separator="," close=")">
                  #{tid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            ORDER BY t.sort ASC, t.created_at ASC, t.id ASC
            </script>
            """)
    List<TaskPlanningRow> findActivePlanningRowsByIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("taskIds") List<UUID> taskIds
    );

    class StatusCountRow {
        private UUID statusId;
        private long taskCount;

        public UUID getStatusId() {
            return statusId;
        }

        public void setStatusId(UUID statusId) {
            this.statusId = statusId;
        }

        public long getTaskCount() {
            return taskCount;
        }

        public void setTaskCount(long taskCount) {
            this.taskCount = taskCount;
        }
    }

    @Select("""
            <script>
            SELECT status_id, COUNT(*) AS task_count
            FROM tasks
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            GROUP BY status_id
            </script>
            """)
    List<StatusCountRow> countTasksByStatusIdInNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds
    );

    @Update("""
            <script>
            UPDATE tasks
            SET status_id = #{toStatusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                updated_at = #{updatedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND status_id = #{fromStatusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND node_id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int migrateTaskStatusInNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("fromStatusId") UUID fromStatusId,
            @Param("toStatusId") UUID toStatusId,
            @Param("updatedAt") Instant updatedAt
    );

    @Update("""
            <script>
            UPDATE tasks t
            SET status_id = COALESCE(
                    (SELECT ws_def.id
                     FROM workflow_statuses ws_def
                     WHERE ws_def.workspace_id = t.workspace_id
                       AND ws_def.scope_node_id IS NULL
                       AND ws_def.category = ws_old.category
                     ORDER BY ws_def.sort ASC, ws_def.id ASC
                     LIMIT 1),
                    (SELECT ws_fb.id
                     FROM workflow_statuses ws_fb
                     WHERE ws_fb.workspace_id = t.workspace_id
                       AND ws_fb.scope_node_id IS NULL
                     ORDER BY ws_fb.is_default DESC, ws_fb.sort ASC, ws_fb.id ASC
                     LIMIT 1)
                ),
                updated_at = #{updatedAt}
            FROM workflow_statuses ws_old
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND ws_old.workspace_id = t.workspace_id
              AND ws_old.id = t.status_id
              AND ws_old.scope_node_id IN
              <foreach item="nid" collection="deletedScopeNodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int remapStrayTasksFromDeletedScopes(
            @Param("workspaceId") UUID workspaceId,
            @Param("deletedScopeNodeIds") List<UUID> deletedScopeNodeIds,
            @Param("updatedAt") Instant updatedAt
    );

    @Update("""
            UPDATE tasks
            SET status_id = #{statusId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int updateTaskStatusOnly(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("statusId") UUID statusId,
            @Param("updatedAt") Instant updatedAt
    );
}
