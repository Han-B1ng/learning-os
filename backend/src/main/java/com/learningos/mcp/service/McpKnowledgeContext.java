package com.learningos.mcp.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.graph.service.GraphService;
import com.learningos.graph.vo.GraphNodeResponse;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.planning.service.ReviewRecordService;
import com.learningos.task.service.ExternalResourceService;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskDetailResponse;
import com.learningos.task.vo.TaskResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class McpKnowledgeContext {

    static final Set<String> SECTIONS = Set.of("stats", "links", "tasks", "subtasks", "dependencies", "resources", "reviews");

    private final KnowledgeNodeService nodes;
    private final GraphService graphs;
    private final TaskService tasks;
    private final ExternalResourceService resources;
    private final ReviewRecordService reviews;
    private final ObjectMapper json;

    public McpKnowledgeContext(KnowledgeNodeService nodes, GraphService graphs, TaskService tasks,
                               ExternalResourceService resources, ReviewRecordService reviews, ObjectMapper json) {
        this.nodes = nodes;
        this.graphs = graphs;
        this.tasks = tasks;
        this.resources = resources;
        this.reviews = reviews;
        this.json = json;
    }

    static List<Map<String, Object>> outline(List<GraphNodeResponse> nodes) {
        return nodes.stream().map(node -> fields(
                "id", node.id(), "parentId", node.parentId(), "name", node.name(),
                "effectiveTaskCount", node.effectiveTaskCount(), "doneCount", node.doneCount(),
                "defaultColorKey", node.defaultColorKey())).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<String, Object> batch(UUID workspaceId, List<UUID> nodeIds, List<UUID> taskIds, Set<String> include) {
        Map<UUID, NodePath> index = new LinkedHashMap<>();
        indexTree(nodes.getTree(workspaceId, true), null, index);
        boolean hasNodes = nodeIds.stream().anyMatch(index::containsKey);
        WorkspaceGraphResponse graph = hasNodes && (include.contains("stats") || include.contains("links"))
                ? graphs.getWorkspaceGraph(workspaceId, true)
                : new WorkspaceGraphResponse(workspaceId, List.of(), List.of());
        Map<UUID, GraphNodeResponse> stats = graph.nodes().stream()
                .collect(Collectors.toMap(GraphNodeResponse::id, Function.identity()));

        List<Map<String, Object>> foundNodes = new ArrayList<>();
        List<Map<String, Object>> foundTasks = new ArrayList<>();
        List<UUID> notFound = new ArrayList<>();
        for (UUID id : nodeIds) {
            NodePath entry = index.get(id);
            if (entry == null) {
                notFound.add(id);
                continue;
            }
            KnowledgeTreeNodeResponse node = entry.node();
            Map<String, Object> item = fields("id", id, "name", node.name(), "path", entry.path(),
                    "parentId", node.parentId(), "version", node.version());
            item.put("description", node.description());
            if (include.contains("stats") && stats.containsKey(id)) {
                GraphNodeResponse stat = stats.get(id);
                item.put("stats", fields("effectiveTaskCount", stat.effectiveTaskCount(), "doneCount", stat.doneCount(),
                        "inProgressCount", stat.inProgressCount(), "reviewCount", stat.reviewCount(),
                        "backlogCount", stat.backlogCount(), "todoCount", stat.todoCount(),
                        "completionRate", stat.completionRate(), "defaultColorKey", stat.defaultColorKey()));
            }
            if (include.contains("links")) {
                item.put("outgoingLinks", graph.links().stream().filter(link -> id.equals(link.sourceNodeId()))
                        .map(link -> index.get(link.targetNodeId())).filter(Objects::nonNull)
                        .map(McpKnowledgeContext::summary).toList());
                item.put("backlinks", graph.links().stream().filter(link -> id.equals(link.targetNodeId()))
                        .map(link -> index.get(link.sourceNodeId())).filter(Objects::nonNull)
                        .map(McpKnowledgeContext::summary).toList());
            }
            if (include.contains("tasks")) {
                item.put("tasks", tasks.listTasks(workspaceId, id, false, null, null, false, true, null).stream()
                        .filter(task -> task.parentTaskId() == null && task.archivedAt() == null)
                        .map(McpKnowledgeContext::taskSummary).toList());
            }
            addRelated(item, workspaceId, id, null, include);
            foundNodes.add(item);
        }
        for (UUID id : taskIds) {
            TaskDetailResponse task;
            try {
                task = tasks.getTaskDetail(workspaceId, id);
            } catch (ResourceNotFoundException missing) {
                notFound.add(id);
                continue;
            }
            Map<String, Object> item = json.convertValue(task, new TypeReference<>() {});
            NodePath entry = index.get(task.nodeId());
            if (entry != null || task.nodeId() == null) {
                item.put("nodePath", entry == null ? "Inbox" : entry.path());
            }
            if (include.contains("subtasks")) {
                item.put("subtasks", task.subtasks().stream().map(McpKnowledgeContext::taskSummary).toList());
            } else {
                item.remove("subtasks");
            }
            if (!include.contains("links")) {
                item.remove("linkedNodes");
            }
            if (!include.contains("dependencies")) {
                item.remove("blockedBy");
                item.remove("blocking");
            }
            addRelated(item, workspaceId, null, id, include);
            foundTasks.add(item);
        }
        return Map.of("nodes", foundNodes, "tasks", foundTasks, "notFound", notFound.stream().distinct().toList());
    }

    private void addRelated(Map<String, Object> item, UUID workspaceId, UUID nodeId, UUID taskId, Set<String> include) {
        if (include.contains("resources")) {
            item.put("resources", resources.listResources(workspaceId, nodeId, taskId));
        }
        if (include.contains("reviews")) {
            item.put("reviews", taskId == null ? reviews.listReviews(workspaceId, nodeId, null, null, 5)
                    : reviews.listTaskReviews(workspaceId, taskId));
        }
    }

    private static void indexTree(List<KnowledgeTreeNodeResponse> tree, String parentPath, Map<UUID, NodePath> index) {
        for (KnowledgeTreeNodeResponse node : tree) {
            String path = parentPath == null ? node.name() : parentPath + " / " + node.name();
            index.put(node.id(), new NodePath(node, path));
            indexTree(node.children(), path, index);
        }
    }

    private static Map<String, Object> summary(NodePath entry) {
        return fields("id", entry.node().id(), "name", entry.node().name(), "path", entry.path());
    }

    static Map<String, Object> taskSummary(TaskResponse task) {
        return fields("id", task.id(), "identifier", task.identifier(), "title", task.title(), "nodeId", task.nodeId(),
                "statusId", task.statusId(), "priority", task.priority(), "isBlocked", task.isBlocked(),
                "version", task.version());
    }

    static Map<String, Object> fields(Object... entries) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            if (entries[i + 1] != null) {
                result.put((String) entries[i], entries[i + 1]);
            }
        }
        return result;
    }

    private record NodePath(KnowledgeTreeNodeResponse node, String path) {
    }
}
