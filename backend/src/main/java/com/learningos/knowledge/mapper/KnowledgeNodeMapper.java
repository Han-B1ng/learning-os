package com.learningos.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.learningos.knowledge.entity.KnowledgeNodeEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Mapper
public interface KnowledgeNodeMapper extends BaseMapper<KnowledgeNodeEntity> {

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE id = #{nodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            FOR UPDATE
            """)
    KnowledgeNodeEntity findActiveNodeForUpdate(@Param("nodeId") UUID nodeId, @Param("workspaceId") UUID workspaceId);

    /**
     * Acquires a PostgreSQL transaction-scoped advisory lock for the given workspace lock key
     * (derived from workspace UUID MSB ^ LSB) so concurrent subtree moves/trashes/restores serialize (DEC-030).
     */
    @Select("SELECT pg_advisory_xact_lock(#{lockKey})")
    Object acquireWorkspaceMoveLock(@Param("lockKey") long lockKey);

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    List<KnowledgeNodeEntity> findAllByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    List<KnowledgeNodeEntity> findActiveByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND archived_at IS NULL
            ORDER BY sort ASC, created_at ASC, id ASC
            """)
    List<KnowledgeNodeEntity> findUnarchivedByWorkspaceOrdered(@Param("workspaceId") UUID workspaceId);

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
            """)
    KnowledgeNodeEntity findActiveByIdAndWorkspace(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND archived_at IS NULL
            """)
    KnowledgeNodeEntity findUnarchivedByIdAndWorkspace(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
            """)
    KnowledgeNodeEntity findTrashedByIdAndWorkspace(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Select("""
            SELECT id, workspace_id, parent_id, name, description, icon, sort, is_favorite, pinned_x, pinned_y,
                   archived_at, deleted_at, version, created_at, updated_at
            FROM knowledge_nodes
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            """)
    KnowledgeNodeEntity findAnyByIdAndWorkspace(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId
    );

    @Select("""
            SELECT name
            FROM knowledge_nodes
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND archived_at IS NULL
            FOR SHARE
            """)
    String findActiveNodeNameForShare(@Param("id") UUID id, @Param("workspaceId") UUID workspaceId);

    @Update("""
            UPDATE knowledge_nodes
            SET name = #{name},
                description = #{description},
                icon = #{icon},
                sort = #{sort},
                is_favorite = #{isFavorite},
                pinned_x = #{pinnedX},
                pinned_y = #{pinnedY},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int updateNodeFieldsAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("name") String name,
            @Param("description") String description,
            @Param("icon") String icon,
            @Param("sort") int sort,
            @Param("isFavorite") boolean isFavorite,
            @Param("pinnedX") Double pinnedX,
            @Param("pinnedY") Double pinnedY,
            @Param("expectedVersion") long expectedVersion,
            @Param("updatedAt") Instant updatedAt
    );

    /**
     * Recursive CTE checking whether {@code candidateId} is {@code ancestorId} itself or any descendant of it
     * within the same workspace. Must be invoked while holding {@link #acquireWorkspaceMoveLock(long)}.
     */
    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{ancestorId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
                UNION ALL
                SELECT child.id
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NULL
            )
            SELECT EXISTS (
                SELECT 1
                FROM subtree
                WHERE id = #{candidateId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            )
            """)
    boolean isDescendantOrSelf(
            @Param("workspaceId") UUID workspaceId,
            @Param("ancestorId") UUID ancestorId,
            @Param("candidateId") UUID candidateId
    );

    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{rootNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
                UNION ALL
                SELECT child.id
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NULL
            )
            SELECT id FROM subtree
            """)
    List<UUID> findActiveSubtreeNodeIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("rootNodeId") UUID rootNodeId
    );

    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{rootNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NOT NULL
                UNION ALL
                SELECT child.id
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NOT NULL
            )
            SELECT id FROM subtree
            """)
    List<UUID> findTrashedSubtreeNodeIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("rootNodeId") UUID rootNodeId
    );

    /**
     * Explicit SQL update for subtree move so {@code parent_id} can be set to NULL (moving to top-level)
     * while atomically checking and incrementing {@code version}.
     */
    @Update("""
            UPDATE knowledge_nodes
            SET parent_id = #{parentId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                sort = #{sort},
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NULL
            """)
    int moveNodeAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("parentId") UUID parentId,
            @Param("sort") int sort,
            @Param("expectedVersion") long expectedVersion,
            @Param("updatedAt") Instant updatedAt
    );

    @Update("""
            <script>
            UPDATE knowledge_nodes
            SET deleted_at = #{deletedAt},
                version = version + 1,
                updated_at = #{deletedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int trashNodesByIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("deletedAt") Instant deletedAt
    );

    @Update("""
            UPDATE knowledge_nodes
            SET parent_id = #{parentId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler},
                deleted_at = NULL,
                version = version + 1,
                updated_at = #{restoredAt}
            WHERE id = #{id, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND version = #{expectedVersion}
              AND deleted_at IS NOT NULL
            """)
    int restoreRootNodeAtomic(
            @Param("id") UUID id,
            @Param("workspaceId") UUID workspaceId,
            @Param("parentId") UUID parentId,
            @Param("expectedVersion") long expectedVersion,
            @Param("restoredAt") Instant restoredAt
    );

    @Update("""
            <script>
            UPDATE knowledge_nodes
            SET deleted_at = NULL,
                version = version + 1,
                updated_at = #{restoredAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NOT NULL
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int restoreTrashedNodesByIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("restoredAt") Instant restoredAt
    );

    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{rootNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                UNION ALL
                SELECT child.id
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            )
            SELECT id FROM subtree
            """)
    List<UUID> findAllSubtreeNodeIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("rootNodeId") UUID rootNodeId
    );

    @Update("""
            <script>
            UPDATE knowledge_nodes
            SET parent_id = NULL
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int clearParentForNodes(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds
    );

    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id, archived_at
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{rootNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
                UNION ALL
                SELECT child.id, child.archived_at
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NULL
            )
            SELECT id FROM subtree WHERE archived_at IS NULL
            """)
    List<UUID> findUnarchivedSubtreeNodeIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("rootNodeId") UUID rootNodeId
    );

    @Select("""
            WITH RECURSIVE subtree AS (
                SELECT id, archived_at
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND id = #{rootNodeId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
                  AND archived_at IS NOT NULL
                UNION ALL
                SELECT child.id, child.archived_at
                FROM knowledge_nodes child
                INNER JOIN subtree s ON child.parent_id = s.id
                WHERE child.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND child.deleted_at IS NULL
            )
            SELECT id FROM subtree WHERE archived_at IS NOT NULL
            """)
    List<UUID> findArchivedSubtreeNodeIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("rootNodeId") UUID rootNodeId
    );

    @Update("""
            <script>
            UPDATE knowledge_nodes
            SET archived_at = #{archivedAt},
                version = version + 1,
                updated_at = #{archivedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND archived_at IS NULL
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int archiveNodesByIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("archivedAt") Instant archivedAt
    );

    @Update("""
            <script>
            UPDATE knowledge_nodes
            SET archived_at = NULL,
                version = version + 1,
                updated_at = #{updatedAt}
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND deleted_at IS NULL
              AND archived_at IS NOT NULL
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int unarchiveNodesByIds(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds,
            @Param("updatedAt") Instant updatedAt
    );

    @Delete("""
            <script>
            DELETE FROM knowledge_nodes
            WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              AND id IN
              <foreach item="nid" collection="nodeIds" open="(" separator="," close=")">
                  #{nid, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
              </foreach>
            </script>
            """)
    int deleteNodesByIdsPermanent(
            @Param("workspaceId") UUID workspaceId,
            @Param("nodeIds") List<UUID> nodeIds
    );
}
