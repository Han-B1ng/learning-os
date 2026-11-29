package com.learningos.knowledge.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface KnowledgeBacklinkMapper {

    class NodeBacklinkRow {
        private UUID id;
        private String name;
        private String icon;
        private UUID linkId;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getIcon() { return icon; }
        public void setIcon(String icon) { this.icon = icon; }
        public UUID getLinkId() { return linkId; }
        public void setLinkId(UUID linkId) { this.linkId = linkId; }
    }

    class TaskBacklinkRow {
        private UUID id;
        private String identifier;
        private String title;
        private UUID nodeId;
        private UUID statusId;
        private String priority;

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getIdentifier() { return identifier; }
        public void setIdentifier(String identifier) { this.identifier = identifier; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public UUID getNodeId() { return nodeId; }
        public void setNodeId(UUID nodeId) { this.nodeId = nodeId; }
        public UUID getStatusId() { return statusId; }
        public void setStatusId(UUID statusId) { this.statusId = statusId; }
        public String getPriority() { return priority; }
        public void setPriority(String priority) { this.priority = priority; }
    }

    @Select("""
            SELECT kn.id, kn.name, kn.icon, kl.id AS link_id
            FROM knowledge_links kl
            INNER JOIN knowledge_nodes kn
              ON kn.workspace_id = kl.workspace_id
             AND kn.deleted_at IS NULL
             AND (
                   (kl.source_node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                    AND kn.id = kl.target_node_id)
                OR (kl.target_node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                    AND kn.id = kl.source_node_id)
             )
            WHERE kl.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY kl.created_at ASC, kn.id ASC
            """)
    List<NodeBacklinkRow> findLinkedNodes(@Param("workspaceId") UUID workspaceId, @Param("nodeId") UUID nodeId);

    @Select("""
            SELECT
                t.id,
                (w.issue_prefix || '-' || t.task_number) AS identifier,
                t.title,
                t.node_id,
                t.status_id,
                t.priority
            FROM task_knowledge_links tkl
            INNER JOIN tasks t
              ON t.workspace_id = tkl.workspace_id
             AND t.id = tkl.task_id
             AND t.deleted_at IS NULL
            INNER JOIN workspaces w
              ON w.id = t.workspace_id
            WHERE tkl.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND tkl.node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY tkl.created_at ASC, t.id ASC
            """)
    List<TaskBacklinkRow> findLinkedTasks(@Param("workspaceId") UUID workspaceId, @Param("nodeId") UUID nodeId);

    @Select("""
            SELECT id, name, icon, NULL::uuid AS link_id
            FROM knowledge_nodes
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND id <> #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND POSITION('[[' || #{nodeName} || ']]' IN COALESCE(description, '')) > 0
            ORDER BY name ASC, id ASC
            """)
    List<NodeBacklinkRow> findNodesMentioning(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId,
            @Param("nodeName") String nodeName
    );

    @Select("""
            SELECT
                t.id,
                (w.issue_prefix || '-' || t.task_number) AS identifier,
                t.title,
                t.node_id,
                t.status_id,
                t.priority
            FROM tasks t
            INNER JOIN workspaces w
              ON w.id = t.workspace_id
            WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND t.deleted_at IS NULL
              AND POSITION('[[' || #{nodeName} || ']]' IN COALESCE(t.description, '')) > 0
            ORDER BY t.task_number ASC, t.id ASC
            """)
    List<TaskBacklinkRow> findTasksMentioning(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeName") String nodeName
    );
}
