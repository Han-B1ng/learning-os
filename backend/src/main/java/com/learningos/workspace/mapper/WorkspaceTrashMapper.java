package com.learningos.workspace.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface WorkspaceTrashMapper {

    class TrashedNodeRow {
        private UUID id;
        private String name;
        private UUID parentId;
        private boolean parentActive;
        private Instant deletedAt;
        private long version;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public UUID getParentId() { return parentId; }
        public void setParentId(UUID parentId) { this.parentId = parentId; }
        public boolean isParentActive() { return parentActive; }
        public void setParentActive(boolean parentActive) { this.parentActive = parentActive; }
        public Instant getDeletedAt() { return deletedAt; }
        public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
        public long getVersion() { return version; }
        public void setVersion(long version) { this.version = version; }
    }

    class TrashedTaskRow {
        private UUID id;
        private String taskKey;
        private String title;
        private UUID primaryNodeId;
        private String primaryNodeName;
        private boolean primaryNodeActive;
        private Instant deletedAt;
        private long version;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getTaskKey() { return taskKey; }
        public void setTaskKey(String taskKey) { this.taskKey = taskKey; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public UUID getPrimaryNodeId() { return primaryNodeId; }
        public void setPrimaryNodeId(UUID primaryNodeId) { this.primaryNodeId = primaryNodeId; }
        public String getPrimaryNodeName() { return primaryNodeName; }
        public void setPrimaryNodeName(String primaryNodeName) { this.primaryNodeName = primaryNodeName; }
        public boolean isPrimaryNodeActive() { return primaryNodeActive; }
        public void setPrimaryNodeActive(boolean primaryNodeActive) { this.primaryNodeActive = primaryNodeActive; }
        public Instant getDeletedAt() { return deletedAt; }
        public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
        public long getVersion() { return version; }
        public void setVersion(long version) { this.version = version; }
    }

    @Select("""
            SELECT
                n.id,
                n.name,
                n.parent_id,
                CASE
                    WHEN n.parent_id IS NULL THEN TRUE
                    WHEN p.id IS NOT NULL AND p.deleted_at IS NULL THEN TRUE
                    ELSE FALSE
                END AS parent_active,
                n.deleted_at,
                n.version
            FROM knowledge_nodes n
            LEFT JOIN knowledge_nodes p
              ON p.workspace_id = n.workspace_id AND p.id = n.parent_id
            WHERE n.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND n.deleted_at IS NOT NULL
            ORDER BY n.deleted_at DESC, n.id ASC
            """)
    List<TrashedNodeRow> findTrashedNodes(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT
                t.id,
                (w.issue_prefix || '-' || t.task_number) AS task_key,
                t.title,
                t.node_id AS primary_node_id,
                kn.name AS primary_node_name,
                CASE
                    WHEN t.node_id IS NULL THEN TRUE
                    WHEN kn.id IS NOT NULL AND kn.deleted_at IS NULL THEN TRUE
                    ELSE FALSE
                END AS primary_node_active,
                t.deleted_at,
                t.version
            FROM tasks t
            INNER JOIN workspaces w
              ON w.id = t.workspace_id
            LEFT JOIN knowledge_nodes kn
              ON kn.workspace_id = t.workspace_id AND kn.id = t.node_id
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NOT NULL
            ORDER BY t.deleted_at DESC, t.id ASC
            """)
    List<TrashedTaskRow> findTrashedTasks(@Param("workspaceId") UUID workspaceId);
}
