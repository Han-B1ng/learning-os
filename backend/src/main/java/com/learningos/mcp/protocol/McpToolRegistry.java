package com.learningos.mcp.protocol;

import com.learningos.activity.dto.CreateCommentRequest;
import com.learningos.common.identity.RequestActor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Registry of the curated MCP toolset with per-tool permission requirements and concise JSON Schemas.
 * Never exposes permanent deletion or authorization management to AI connections (DEC-027).
 */
public final class McpToolRegistry {

    public record ToolDefinition(
            String name,
            String description,
            Set<String> anyRequiredPermissions,
            Map<String, Object> inputSchema
    ) {
        public boolean isAllowedFor(RequestActor actor) {
            for (String perm : anyRequiredPermissions) {
                if (actor.hasPermission(perm)) {
                    return true;
                }
            }
            return false;
        }

        public Map<String, Object> toMcpWireFormat() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("name", name);
            map.put("description", description);
            map.put("inputSchema", inputSchema);
            return map;
        }
    }

    private static final Map<String, Object> UUID_PROPERTY = Map.of("type", "string", "format", "uuid");

    private static final List<ToolDefinition> TOOLS = List.of(
            tool("search_knowledge", "Find nodes, tasks, reviews and resources with snippets.", Set.of("read"),
                    List.of("workspaceId", "query"), "query", Map.of("type", "string"),
                    "types", array(choice("node", "task", "review", "resource")),
                    "nodeId", UUID_PROPERTY, "includeSubtree", Map.of("type", "boolean"),
                    "limit", Map.of("type", "integer", "minimum", 1, "maximum", 50, "default", 15)),
            tool("batch_get_knowledge", "Read full nodes and tasks. Include defaults to all context.", Set.of("read"),
                    List.of("workspaceId"), "nodeIds", Map.of("type", "array", "items", UUID_PROPERTY, "maxItems", 30),
                    "taskIds", Map.of("type", "array", "items", UUID_PROPERTY, "maxItems", 30),
                    "include", array(choice("stats", "links", "tasks", "subtasks", "dependencies", "resources", "reviews"))),
            tool("quick_record", "Create a task with resources. Assign a node with write permission, otherwise use Inbox.",
                    Set.of("capture", "write"), List.of("workspaceId", "title"), "title", Map.of("type", "string", "maxLength", 300),
                    "markdown", Map.of("type", "string"), "nodeId", UUID_PROPERTY,
                    "priority", choice("urgent", "high", "medium", "low", "none"),
                    "resources", array(Map.of("type", "string", "format", "uri"))),
            tool("append_content", "Append Markdown. Capture-only adds a comment. Write can also set task status.",
                    Set.of("capture", "write"), List.of("workspaceId", "targetType", "targetId", "markdown"),
                    "targetType", choice("task", "knowledge_node"), "targetId", UUID_PROPERTY,
                    "markdown", Map.of("type", "string"), "heading", Map.of("type", "string"), "statusId", UUID_PROPERTY),
            tool("link_knowledge", "Add graph links, task nodes and dependencies. Skips duplicates.",
                    Set.of("organize", "write"), List.of("workspaceId"),
                    "nodeLinks", pairs("sourceNodeId", "targetNodeId"), "taskNodes", pairs("taskId", "nodeId"),
                    "taskDependencies", pairs("taskId", "blockerTaskId")),
            new ToolDefinition(
                    "list_workspaces",
                    "List active workspaces authorized for this AI connection.",
                    Set.of("read"),
                    schema(Map.of(), List.of())
            ),
            new ToolDefinition(
                    "get_knowledge_tree",
                    "Get the knowledge tree, subtree task statistics, links, and workflow statuses.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "compact", Map.of("type", "boolean"),
                                    "includeArchived", Map.of("type", "boolean", "description", "Include archived knowledge nodes (default false)")
                            ),
                            List.of("workspaceId")
                    )
            ),
            new ToolDefinition(
                    "list_workflow_statuses",
                    "List workflow statuses and their IDs for an authorized workspace.",
                    Set.of("read"),
                    schema(Map.of("workspaceId", uuidProp("Authorized workspace UUID")), List.of("workspaceId"))
            ),
            new ToolDefinition(
                    "list_activities",
                    "Read workspace activity and progress comments, optionally filtered by entity.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "entityType", Map.of("type", "string", "enum", List.of("task", "knowledge_node")),
                                    "entityId", uuidProp("Optional entity UUID filter"),
                                    "limit", Map.of("type", "integer", "minimum", 1, "maximum", 50, "default", 20),
                                    "cursor", Map.of("type", "string", "description", "Opaque cursor from the previous page")
                            ),
                            List.of("workspaceId")
                    )
            ),
            new ToolDefinition(
                    "get_local_graph",
                    "Get a 1-hop or 2-hop local knowledge graph neighborhood centered on a knowledge node.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Center knowledge node UUID"),
                                    "depth", Map.of("type", "integer", "description", "Neighborhood hop depth (1 or 2, default 1)")
                            ),
                            List.of("workspaceId", "nodeId")
                    )
            ),
            new ToolDefinition(
                    "search_tasks",
                    "List active tasks in an authorized workspace with optional nodeId, includeSubtree, statusId, priority, includeInbox, includeSnoozed, and limit (default 20, max 50).",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Optional knowledge node UUID filter"),
                                    "includeSubtree", Map.of("type", "boolean", "description", "When nodeId is provided, include tasks in all descendant knowledge nodes (default false)"),
                                    "statusId", uuidProp("Workflow status UUID"),
                                    "assigneeUserId", uuidProp("Assignee UUID"),
                                    "priority", Map.of("type", "string", "description", "Optional priority filter (urgent, high, medium, low, none)"),
                                    "query", Map.of("type", "string"),
                                    "compact", Map.of("type", "boolean"),
                                    "includeInbox", Map.of("type", "boolean", "description", "Include unassigned Inbox tasks (default false)"),
                                    "includeSnoozed", Map.of("type", "boolean", "description", "Include currently snoozed tasks (default false)"),
                                    "limit", Map.of("type", "integer", "description", "Max tasks returned (1..50, default 20)")
                            ),
                            List.of("workspaceId")
                    )
            ),
            new ToolDefinition(
                    "get_task_detail",
                    "Get full task details including active subtasks and secondary linked knowledge nodes.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID")
                            ),
                            List.of("workspaceId", "taskId")
                    )
            ),
            new ToolDefinition(
                    "capture_inbox",
                    "Quick-capture a task into the workspace Inbox (nodeId=null, default backlog status).",
                    Set.of("capture", "write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "title", Map.of("type", "string", "description", "Task title (non-blank, max 300 chars)"),
                                    "description", Map.of("type", "string", "description", "Optional Markdown description")
                            ),
                            List.of("workspaceId", "title")
                    )
            ),
            new ToolDefinition(
                    "create_task",
                    "Create an assigned task or single-level subtask in an authorized workspace.",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID (optional if parentTaskId is provided)"),
                                    "parentTaskId", uuidProp("Optional top-level parent task UUID"),
                                    "assigneeUserId", uuidProp("Assignee UUID"),
                                    "title", Map.of("type", "string", "description", "Task title"),
                                    "description", Map.of("type", "string", "description", "Optional description"),
                                    "statusId", uuidProp("Optional workflow status UUID"),
                                    "priority", Map.of("type", "string", "description", "Optional priority (urgent, high, medium, low, none)"),
                                    "startDate", Map.of("type", "string", "format", "date", "description", "Optional planned start date (YYYY-MM-DD)"),
                                    "dueDate", Map.of("type", "string", "format", "date", "description", "Optional due date (YYYY-MM-DD)"),
                                    "snoozedUntil", Map.of("type", "string", "format", "date-time", "description", "Optional snooze-until UTC timestamp (ISO-8601)"),
                                    "sort", Map.of("type", "integer", "description", "Optional sort order")
                            ),
                            List.of("workspaceId", "title")
                    )
            ),
            new ToolDefinition(
                    "update_task",
                    "Update task title, description, statusId, priority, dates, snooze, or sort with optimistic locking (optional version).",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version"),
                                    "title", Map.of("type", "string", "description", "Updated title"),
                                    "description", Map.of("type", "string", "description", "Updated description"),
                                    "statusId", uuidProp("Updated workflow status UUID"),
                                    "priority", Map.of("type", "string", "description", "Updated priority (urgent, high, medium, low, none)"),
                                    "startDate", Map.of("type", "string", "format", "date", "description", "Updated planned start date (YYYY-MM-DD)"),
                                    "dueDate", Map.of("type", "string", "format", "date", "description", "Updated due date (YYYY-MM-DD)"),
                                    "snoozedUntil", Map.of("type", "string", "format", "date-time", "description", "Updated snooze-until UTC timestamp (ISO-8601)"),
                                    "clearSnooze", Map.of("type", "boolean", "description", "Clear snooze"),
                                    "assigneeUserId", uuidProp("Assignee UUID"),
                                    "clearAssignee", Map.of("type", "boolean"),
                                    "sort", Map.of("type", "integer", "description", "Updated sort order")
                            ),
                            List.of("workspaceId", "taskId")
                    )
            ),
            new ToolDefinition(
                    "organize_task",
                    "Assign an Inbox task to a knowledge node, move a task across nodes, or change parentTaskId (optional version).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "version", Map.of("type", "integer", "description", "Optional optimistic lock version"),
                                    "nodeId", uuidProp("Target knowledge node UUID (or null for Inbox)"),
                                    "parentTaskId", uuidProp("Target parent task UUID (or null for top-level)"),
                                    "statusId", uuidProp("Optional workflow status UUID")
                            ),
                            List.of("workspaceId", "taskId")
                    )
            ),
            new ToolDefinition(
                    "create_knowledge_node",
                    "Create a knowledge node in an authorized workspace (parentId=null creates a top-level node).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "parentId", uuidProp("Optional parent node UUID"),
                                    "name", Map.of("type", "string", "description", "Node name"),
                                    "description", Map.of("type", "string", "description", "Optional description"),
                                    "icon", Map.of("type", "string", "description", "Optional icon"),
                                    "sort", Map.of("type", "integer", "description", "Optional sort order")
                            ),
                            List.of("workspaceId", "name")
                    )
            ),
            new ToolDefinition(
                    "move_knowledge_node",
                    "Move a knowledge node subtree safely with cycle detection and optimistic locking (version required).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID to move"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version"),
                                    "parentId", uuidProp("Target parent node UUID (or null to move to top level)"),
                                    "sort", Map.of("type", "integer", "description", "Optional new sort order")
                            ),
                            List.of("workspaceId", "nodeId", "version")
                    )
            ),
            new ToolDefinition(
                    "update_knowledge_node",
                    "Update node metadata or favorite status with optional optimistic locking.",
                    Set.of("organize", "write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version"),
                                    "name", Map.of("type", "string", "maxLength", 200),
                                    "description", Map.of("type", "string"),
                                    "icon", Map.of("type", "string", "maxLength", 64),
                                    "sort", Map.of("type", "integer"),
                                    "isFavorite", Map.of("type", "boolean")
                            ),
                            List.of("workspaceId", "nodeId")
                    )
            ),
            new ToolDefinition(
                    "archive_knowledge_node",
                    "Archive a knowledge node and its unarchived descendants (version required).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version")
                            ),
                            List.of("workspaceId", "nodeId", "version")
                    )
            ),
            new ToolDefinition(
                    "unarchive_knowledge_node",
                    "Unarchive a knowledge node and its archived descendants (version required).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version")
                            ),
                            List.of("workspaceId", "nodeId", "version")
                    )
            ),
            new ToolDefinition(
                    "create_knowledge_link",
                    "Link two knowledge nodes in the same authorized workspace.",
                    Set.of("organize", "write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "sourceNodeId", uuidProp("Source knowledge node UUID"),
                                    "targetNodeId", uuidProp("Target knowledge node UUID")
                            ),
                            List.of("workspaceId", "sourceNodeId", "targetNodeId")
                    )
            ),
            new ToolDefinition(
                    "add_task_dependency",
                    "Add a prerequisite task to a task in the same workspace, with cycle protection.",
                    Set.of("write", "organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Blocked task UUID"),
                                    "blockerTaskId", uuidProp("Prerequisite task UUID")
                            ),
                            List.of("workspaceId", "taskId", "blockerTaskId")
                    )
            ),
            new ToolDefinition(
                    "link_task_node",
                    "Add a secondary knowledge node link to a task in the same workspace.",
                    Set.of("organize", "write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "nodeId", uuidProp("Secondary knowledge node UUID")
                            ),
                            List.of("workspaceId", "taskId", "nodeId")
                    )
            ),
            new ToolDefinition(
                    "add_external_resource",
                    "Attach an HTTP or HTTPS learning resource to a node, a task, or both.",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "title", Map.of("type", "string", "maxLength", 200),
                                    "url", Map.of("type", "string", "format", "uri", "maxLength", 2048,
                                            "pattern", "^[hH][tT][tT][pP][sS]?://"),
                                    "resourceType", Map.of("type", "string", "enum", List.of("link", "note"), "default", "link"),
                                    "nodeId", uuidProp("Optional knowledge node UUID"),
                                    "taskId", uuidProp("Optional task UUID"),
                                    "sort", Map.of("type", "integer")
                            ),
                            List.of("workspaceId", "title", "url")
                    )
            ),
            new ToolDefinition(
                    "add_progress_comment",
                    "Record a Markdown progress comment on exactly one active task or knowledge node.",
                    Set.of("capture", "write"),
                    progressCommentSchema()
            ),
            new ToolDefinition(
                    "list_planning_horizon",
                    "List cycles, milestones, and optional dueBefore review records in an authorized workspace.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "dueBefore", Map.of("type", "string", "format", "date", "description", "Optional YYYY-MM-DD filter for due reviews"),
                                    "reviewLimit", Map.of("type", "integer", "minimum", 1, "maximum", 50, "default", 20)
                            ),
                            List.of("workspaceId")
                    )
            ),
            new ToolDefinition(
                    "manage_planning_item",
                    "Create/update cycles or milestones, attach/detach tasks, or rollover unfinished cycle tasks.",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "targetType", Map.of("type", "string", "enum", List.of("cycle", "milestone")),
                                    "action", Map.of("type", "string", "enum", List.of("create", "update", "attach_tasks", "detach_task", "rollover")),
                                    "itemId", uuidProp("Cycle or milestone UUID"),
                                    "targetCycleId", uuidProp("Target cycle UUID for rollover"),
                                    "taskId", uuidProp("Task UUID for detach_task"),
                                    "taskIds", Map.of("type", "array", "items", Map.of("type", "string", "format", "uuid")),
                                    "name", Map.of("type", "string", "maxLength", 120),
                                    "goal", Map.of("type", "string", "description", "Cycle goal or milestone description"),
                                    "startDate", Map.of("type", "string", "format", "date"),
                                    "endDate", Map.of("type", "string", "format", "date"),
                                    "targetDate", Map.of("type", "string", "format", "date"),
                                    "status", Map.of("type", "string", "enum", List.of("upcoming", "active", "completed")),
                                    "completed", Map.of("type", "boolean"),
                                    "markSourceCompleted", Map.of("type", "boolean"),
                                    "sort", Map.of("type", "integer"),
                                    "version", Map.of("type", "integer")
                            ),
                            List.of("workspaceId", "targetType", "action")
                    )
            ),
            new ToolDefinition(
                    "record_learning_review",
                    "Record an independent learning review and Feynman note on a node or task without changing task status.",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID (exactly one of nodeId or taskId)"),
                                    "taskId", uuidProp("Task UUID (exactly one of nodeId or taskId)"),
                                    "outcome", Map.of("type", "string", "enum", List.of("solid", "fuzzy", "revisit"), "default", "solid"),
                                    "note", Map.of("type", "string", "maxLength", 10000),
                                    "nextReviewDate", Map.of("type", "string", "format", "date")
                            ),
                            List.of("workspaceId")
                    )
            ),
            new ToolDefinition(
                    "get_effective_node_workflow",
                    "Get effective workflow statuses and nearest-inherited task templates for a knowledge node.",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Knowledge node UUID")
                            ),
                            List.of("workspaceId", "nodeId")
                    )
            ),
            new ToolDefinition(
                    "archive_task_to_notion",
                    "Archive a task summary, comments, and reviews to a Notion page and attach it as an external note.",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "parentPageId", Map.of("type", "string", "description", "Optional parent Notion page ID or URL")
                            ),
                            List.of("workspaceId", "taskId")
                    )
            )
    );

    private McpToolRegistry() {
    }

    public static List<ToolDefinition> allTools() {
        return TOOLS;
    }

    public static List<ToolDefinition> listAllowedTools(RequestActor actor) {
        return TOOLS.stream()
                .filter(tool -> tool.isAllowedFor(actor))
                .toList();
    }

    public static Optional<ToolDefinition> findByName(String name) {
        return TOOLS.stream()
                .filter(tool -> tool.name().equals(name))
                .findFirst();
    }

    private static ToolDefinition tool(String name, String description, Set<String> permissions,
                                       List<String> required, Object... fields) {
        Map<String, Object> properties = orderedMap("workspaceId", UUID_PROPERTY);
        properties.putAll(orderedMap(fields));
        return new ToolDefinition(name, description, permissions, schema(properties, required));
    }

    private static Map<String, Object> choice(String... values) {
        return Map.of("type", "string", "enum", List.of(values));
    }

    private static Map<String, Object> array(Map<String, Object> items) {
        return Map.of("type", "array", "items", items);
    }

    private static Map<String, Object> pairs(String source, String target) {
        return array(schema(Map.of(source, UUID_PROPERTY, target, UUID_PROPERTY), List.of(source, target)));
    }

    private static Map<String, Object> progressCommentSchema() {
        return schema(
                orderedMap(
                        "workspaceId", uuidProp("Authorized workspace UUID"),
                        "body", Map.of("type", "string", "minLength", 1, "maxLength", CreateCommentRequest.MAX_BODY_LENGTH),
                        "taskId", uuidProp("Task UUID. Provide exactly one of taskId or nodeId."),
                        "nodeId", uuidProp("Knowledge node UUID. Provide exactly one of taskId or nodeId.")
                ),
                List.of("workspaceId", "body")
        );
    }

    private static Map<String, Object> uuidProp(String description) {
        return Map.of("type", "string", "format", "uuid", "description", description);
    }

    private static Map<String, Object> schema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", "object");
        map.put("properties", properties);
        if (!required.isEmpty()) {
            map.put("required", required);
        }
        return map;
    }

    private static Map<String, Object> orderedMap(Object... kvPairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kvPairs.length; i += 2) {
            map.put((String) kvPairs[i], kvPairs[i + 1]);
        }
        return map;
    }
}
