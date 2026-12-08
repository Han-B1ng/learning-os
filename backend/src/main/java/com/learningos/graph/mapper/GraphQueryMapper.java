package com.learningos.graph.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.UUID;

@Mapper
public interface GraphQueryMapper {

    /**
     * Computes authoritative subtree-aggregated task statistics for all active knowledge nodes in a workspace.
     * Rules (DOMAIN-GRAPH.md, DEC-012, DEC-030):
     * - Aggregates each node together with all of its active descendants, deduplicated by task ID.
     * - Counts only assigned top-level tasks (node_id IS NOT NULL, parent_task_id IS NULL, deleted_at IS NULL).
     * - Includes categories backlog, todo, in_progress, review, done (excludes canceled).
     * - Archived tasks count only if category = 'done'; archived non-done tasks are excluded.
     */
    @Select("""
            WITH RECURSIVE active_nodes AS (
                SELECT id, parent_id, name, icon, sort, is_favorite, pinned_x, pinned_y, archived_at
                FROM knowledge_nodes
                WHERE workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND deleted_at IS NULL
            ),
            closure AS (
                SELECT id AS ancestor_id, id AS descendant_id, archived_at AS descendant_archived_at
                FROM active_nodes
                UNION ALL
                SELECT c.ancestor_id, n.id AS descendant_id, n.archived_at AS descendant_archived_at
                FROM closure c
                INNER JOIN active_nodes n ON n.parent_id = c.descendant_id
            ),
            effective_tasks AS (
                SELECT t.id, t.node_id, ws.category
                FROM tasks t
                INNER JOIN workflow_statuses ws
                  ON ws.workspace_id = t.workspace_id AND ws.id = t.status_id
                WHERE t.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
                  AND t.node_id IS NOT NULL
                  AND t.parent_task_id IS NULL
                  AND t.deleted_at IS NULL
                  AND ws.category IN ('backlog', 'todo', 'in_progress', 'review', 'done')
                  AND (t.archived_at IS NULL OR ws.category = 'done')
            )
            SELECT
                an.id,
                an.parent_id,
                an.name,
                an.icon,
                an.sort,
                an.is_favorite,
                an.pinned_x,
                an.pinned_y,
                an.archived_at,
                COUNT(DISTINCT et.id) AS effective_task_count,
                COUNT(DISTINCT et.id) FILTER (WHERE et.category = 'done') AS done_count,
                COUNT(DISTINCT et.id) FILTER (WHERE et.category = 'in_progress') AS in_progress_count,
                COUNT(DISTINCT et.id) FILTER (WHERE et.category = 'review') AS review_count,
                COUNT(DISTINCT et.id) FILTER (WHERE et.category = 'backlog') AS backlog_count,
                COUNT(DISTINCT et.id) FILTER (WHERE et.category = 'todo') AS todo_count
            FROM active_nodes an
            LEFT JOIN closure c ON c.ancestor_id = an.id
            LEFT JOIN effective_tasks et
              ON et.node_id = c.descendant_id
             AND (c.descendant_archived_at IS NULL OR et.category = 'done')
            WHERE (#{includeArchived} = true OR an.archived_at IS NULL)
            GROUP BY an.id, an.parent_id, an.name, an.icon, an.sort, an.is_favorite, an.pinned_x, an.pinned_y, an.archived_at
            ORDER BY an.sort ASC, an.id ASC
            """)
    List<GraphNodeStatsRow> queryWorkspaceGraphStats(
            @Param("workspaceId") UUID workspaceId,
            @Param("includeArchived") boolean includeArchived
    );

    @Select("""
            SELECT kl.id, kl.source_node_id, kl.target_node_id, kl.created_at
            FROM knowledge_links kl
            INNER JOIN knowledge_nodes src
              ON src.workspace_id = kl.workspace_id AND src.id = kl.source_node_id
             AND src.deleted_at IS NULL
             AND (#{includeArchived} = true OR src.archived_at IS NULL)
            INNER JOIN knowledge_nodes tgt
              ON tgt.workspace_id = kl.workspace_id AND tgt.id = kl.target_node_id
             AND tgt.deleted_at IS NULL
             AND (#{includeArchived} = true OR tgt.archived_at IS NULL)
            WHERE kl.workspace_id = #{workspaceId, typeHandler=com.learningos.common.mybatis.UuidTypeHandler}
            ORDER BY kl.created_at ASC, kl.id ASC
            """)
    List<GraphLinkRow> queryWorkspaceGraphLinks(
            @Param("workspaceId") UUID workspaceId,
            @Param("includeArchived") boolean includeArchived
    );
}
