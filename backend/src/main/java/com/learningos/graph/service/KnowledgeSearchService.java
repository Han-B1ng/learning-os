package com.learningos.graph.service;

import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.graph.vo.KnowledgeSearchHit;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class KnowledgeSearchService {

    private final NamedParameterJdbcTemplate jdbc;
    private final CurrentUserProvider users;
    private final WorkspaceAccessApi workspaces;

    public KnowledgeSearchService(NamedParameterJdbcTemplate jdbc, CurrentUserProvider users, WorkspaceAccessApi workspaces) {
        this.jdbc = jdbc;
        this.users = users;
        this.workspaces = workspaces;
    }

    public List<Map<String, Object>> searchForMcp(UUID workspaceId, String query, List<String> types,
                                            UUID nodeId, boolean subtree, int limit) {
        return search(workspaceId, query, types, nodeId, subtree, limit, false, (rs, row) -> {
            Map<String, Object> hit = new LinkedHashMap<>();
            for (String field : List.of("type", "id", "node_id", "task_id", "label", "identifier", "path", "snippet")) {
                Object value = rs.getObject(field);
                if (value != null) {
                    String key = switch (field) {
                        case "node_id" -> "nodeId";
                        case "task_id" -> "taskId";
                        case "path" -> "nodePath";
                        default -> field;
                    };
                    hit.put(key, value);
                }
            }
            return hit;
        });
    }

    public List<KnowledgeSearchHit> search(UUID workspaceId, String query, List<String> types,
                                           UUID nodeId, boolean subtree, int limit) {
        return search(workspaceId, query, types, nodeId, subtree, limit, true, (rs, row) ->
                new KnowledgeSearchHit(rs.getString("type"), rs.getObject("id", UUID.class),
                        rs.getObject("node_id", UUID.class), rs.getObject("task_id", UUID.class),
                        rs.getString("label"), rs.getString("identifier"), rs.getString("path"),
                        rs.getString("snippet"), rs.getString("url")));
    }

    private <T> List<T> search(UUID workspaceId, String query, List<String> types, UUID nodeId,
                               boolean subtree, int limit, boolean web, RowMapper<T> mapper) {
        workspaces.requireOwnedWorkspace(workspaceId, users.requireCurrentUser().id());
        if (types.isEmpty()) {
            return List.of();
        }
        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("workspaceId", workspaceId);
        parameters.put("query", query);
        parameters.put("types", types);
        parameters.put("nodeId", nodeId);
        parameters.put("subtree", subtree);
        parameters.put("limit", limit);
        parameters.put("web", web);

        return jdbc.query("""
                WITH RECURSIVE nodes AS (
                    SELECT id, parent_id, name, description, updated_at, name::text AS path,
                           ARRAY[id] AS ancestors
                    FROM knowledge_nodes
                    WHERE workspace_id = :workspaceId AND deleted_at IS NULL AND parent_id IS NULL
                    UNION ALL
                    SELECT n.id, n.parent_id, n.name, n.description, n.updated_at,
                           p.path || ' / ' || n.name, p.ancestors || n.id
                    FROM knowledge_nodes n JOIN nodes p ON p.id = n.parent_id
                    WHERE n.workspace_id = :workspaceId AND n.deleted_at IS NULL
                ), tasks_in_scope AS (
                    SELECT t.id, t.node_id, t.title, t.description, t.updated_at,
                           w.issue_prefix || '-' || t.task_number AS identifier
                    FROM tasks t JOIN workspaces w ON w.id = t.workspace_id
                    WHERE t.workspace_id = :workspaceId AND t.deleted_at IS NULL
                ), candidates AS (
                    SELECT 'node' AS type, id, id AS node_id, NULL::uuid AS task_id,
                           name AS label, NULL AS identifier, description AS body, updated_at, NULL::text AS url
                    FROM nodes
                    UNION ALL
                    SELECT 'task', id, node_id, id, title, identifier, description, updated_at, NULL
                    FROM tasks_in_scope
                    UNION ALL
                    SELECT 'review', r.id, COALESCE(r.node_id, t.node_id), r.task_id,
                           NULL, NULL, r.note, r.updated_at, NULL
                    FROM review_records r LEFT JOIN tasks_in_scope t ON t.id = r.task_id
                    WHERE r.workspace_id = :workspaceId AND (r.task_id IS NULL OR t.id IS NOT NULL)
                    UNION ALL
                    SELECT 'resource', r.id, COALESCE(r.node_id, t.node_id), r.task_id,
                           r.title, NULL, r.url, r.updated_at, r.url
                    FROM external_resources r LEFT JOIN tasks_in_scope t ON t.id = r.task_id
                    WHERE r.workspace_id = :workspaceId AND (r.task_id IS NULL OR t.id IS NOT NULL)
                )
                SELECT c.type, c.id, c.node_id, c.task_id, c.url,
                       CASE WHEN :web THEN COALESCE(c.label, t.title, n.name, 'Inbox') ELSE c.label END AS label,
                       CASE WHEN :web THEN COALESCE(c.identifier, t.identifier) ELSE c.identifier END AS identifier,
                       COALESCE(n.path, 'Inbox') AS path,
                       (CASE WHEN offset_pos.start_at > 1 THEN '…' ELSE '' END) ||
                       substr(snippet_src.text_val, offset_pos.start_at, 158) ||
                       (CASE WHEN length(snippet_src.text_val) >= offset_pos.start_at + 158 THEN '…' ELSE '' END) AS snippet
                FROM candidates c LEFT JOIN nodes n ON n.id = c.node_id
                LEFT JOIN tasks_in_scope t ON t.id = c.task_id
                CROSS JOIN LATERAL (
                    SELECT value, strpos(lower(value), lower(:query)) AS position
                    FROM (VALUES (c.body, 1), (c.label, 2), (c.identifier, 3)) AS fields(value, rank)
                    WHERE strpos(lower(value), lower(:query)) > 0
                    ORDER BY rank LIMIT 1
                ) hit
                CROSS JOIN LATERAL (
                    SELECT CASE
                             WHEN :web THEN hit.value
                             WHEN hit.value IS NOT DISTINCT FROM c.body THEN c.body
                             WHEN c.body IS NOT NULL AND btrim(c.body) <> '' THEN c.body
                             ELSE hit.value
                           END AS text_val,
                           CASE
                             WHEN :web OR hit.value IS NOT DISTINCT FROM c.body THEN hit.position
                             ELSE 1
                           END AS match_pos
                ) snippet_src
                CROSS JOIN LATERAL (SELECT greatest(1, snippet_src.match_pos - 48) AS start_at) offset_pos
                WHERE c.type IN (:types)
                  AND (c.node_id IS NULL OR n.id IS NOT NULL)
                  AND (CAST(:nodeId AS uuid) IS NULL OR n.id = CAST(:nodeId AS uuid)
                       OR (:subtree AND CAST(:nodeId AS uuid) = ANY(n.ancestors)))
                ORDER BY c.updated_at DESC, c.id
                LIMIT :limit
                """, parameters, mapper);
    }
}
