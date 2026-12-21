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
public interface TaskKnowledgeLinkMapper {

    class LinkedNodeRow {
        private UUID nodeId;
        private String nodeName;
        private Instant createdAt;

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

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
            this.createdAt = createdAt;
        }
    }

    @Insert("""
            INSERT INTO task_knowledge_links (workspace_id, task_id, node_id, created_at)
            VALUES (
                #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                #{createdAt}
            )
            ON CONFLICT DO NOTHING
            """)
    int insertLink(
            @Param("workspaceId") UUID workspaceId,
            @Param("taskId") UUID taskId,
            @Param("nodeId") UUID nodeId,
            @Param("createdAt") Instant createdAt
    );

    @Delete("""
            DELETE FROM task_knowledge_links
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteLink(
            @Param("workspaceId") UUID workspaceId,
            @Param("taskId") UUID taskId,
            @Param("nodeId") UUID nodeId
    );

    @Select("""
            SELECT tkl.node_id, kn.name AS node_name, tkl.created_at
            FROM task_knowledge_links tkl
            INNER JOIN knowledge_nodes kn
              ON kn.workspace_id = tkl.workspace_id AND kn.id = tkl.node_id AND kn.deleted_at IS NULL
            WHERE tkl.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND tkl.task_id = #{taskId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY tkl.created_at ASC, tkl.node_id ASC
            """)
    List<LinkedNodeRow> findActiveLinkedNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("taskId") UUID taskId
    );
}
