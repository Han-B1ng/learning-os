package com.learningos.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.knowledge.entity.KnowledgeLinkEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface KnowledgeLinkMapper extends BaseMapper<KnowledgeLinkEntity> {

    @Insert("""
            INSERT INTO knowledge_links (id, workspace_id, source_node_id, target_node_id, created_at)
            VALUES (#{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                    #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                    #{sourceNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                    #{targetNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}, #{createdAt})
            ON CONFLICT ON CONSTRAINT uq_knowledge_links_workspace_pair DO NOTHING
            """)
    int insertIfAbsent(KnowledgeLinkEntity link);

    @Select("""
            SELECT kl.id, kl.workspace_id, kl.source_node_id, kl.target_node_id, kl.created_at
            FROM knowledge_links kl
            INNER JOIN knowledge_nodes src
              ON src.workspace_id = kl.workspace_id AND src.id = kl.source_node_id AND src.deleted_at IS NULL
            INNER JOIN knowledge_nodes tgt
              ON tgt.workspace_id = kl.workspace_id AND tgt.id = kl.target_node_id AND tgt.deleted_at IS NULL
            WHERE kl.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND (
                  kl.source_node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  OR kl.target_node_id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              )
            ORDER BY kl.created_at ASC, kl.id ASC
            """)
    List<KnowledgeLinkEntity> findActiveBidirectionalLinks(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeId") UUID nodeId
    );

    @Select("""
            SELECT id, workspace_id, source_node_id, target_node_id, created_at
            FROM knowledge_links
            WHERE id = #{linkId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    KnowledgeLinkEntity findByIdAndWorkspace(
            @Param("linkId") UUID linkId,
            @Param("workspaceId") UUID workspaceId
    );

    @Delete("""
            DELETE FROM knowledge_links
            WHERE id = #{linkId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    int deleteByIdAndWorkspace(
            @Param("linkId") UUID linkId,
            @Param("workspaceId") UUID workspaceId
    );
}
