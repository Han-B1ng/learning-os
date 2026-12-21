package com.learningos.task.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.learningos.task.api.TaskExportQueryApi;
import com.learningos.task.entity.ExternalResourceEntity;
import com.learningos.task.mapper.ExternalResourceMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class TaskExportQueryService implements TaskExportQueryApi {

    private final JdbcTemplate jdbc;
    private final ExternalResourceMapper resources;

    public TaskExportQueryService(JdbcTemplate jdbc, ExternalResourceMapper resources) {
        this.jdbc = jdbc;
        this.resources = resources;
    }

    @Override
    public Snapshot loadTasks(UUID workspaceId) {
        var tasks = jdbc.query("""
                SELECT t.id, t.node_id, t.parent_task_id, t.task_number, t.title, t.description,
                       s.name AS status, s.category = 'done' AS done,
                       t.priority, t.start_date, t.due_date, t.updated_at
                FROM tasks t
                JOIN workflow_statuses s ON s.workspace_id = t.workspace_id AND s.id = t.status_id
                WHERE t.workspace_id = ? AND t.deleted_at IS NULL
                ORDER BY t.task_number
                """, (rs, row) -> new Task(
                rs.getObject("id", UUID.class), rs.getObject("node_id", UUID.class),
                rs.getObject("parent_task_id", UUID.class), rs.getLong("task_number"),
                rs.getString("title"), rs.getString("description"), rs.getString("status"),
                rs.getBoolean("done"), rs.getString("priority"), rs.getObject("start_date", LocalDate.class),
                rs.getObject("due_date", LocalDate.class), rs.getObject("updated_at", OffsetDateTime.class).toInstant()),
                workspaceId);
        var dependencies = jdbc.query("""
                SELECT blocker_task_id, blocked_task_id FROM task_dependencies
                WHERE workspace_id = ? ORDER BY blocker_task_id, blocked_task_id
                """, (rs, row) -> new Dependency(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)),
                workspaceId);
        var resourceRows = resources.selectList(Wrappers.lambdaQuery(ExternalResourceEntity.class)
                .eq(ExternalResourceEntity::getWorkspaceId, workspaceId)
                .orderByAsc(ExternalResourceEntity::getSort, ExternalResourceEntity::getId));
        return new Snapshot(tasks, dependencies, resourceRows.stream()
                .map(r -> new Resource(r.getTaskId() != null ? r.getTaskId() : r.getNodeId(), r.getTitle(), r.getUrl()))
                .toList());
    }
}
