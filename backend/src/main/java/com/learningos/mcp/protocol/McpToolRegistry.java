package com.learningos.mcp.protocol;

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

    private static final List<ToolDefinition> TOOLS = List.of(
            new ToolDefinition(
                    "list_workspaces",
                    "List active workspaces authorized for this AI connection.",
                    Set.of("read"),
                    schema(Map.of(), List.of())
            ),
            new ToolDefinition(
                    "get_knowledge_tree",
                    "Get the knowledge tree and subtree-aggregated task statistics for an authorized workspace.",
                    Set.of("read"),
                    schema(Map.of("workspaceId", uuidProp("Authorized workspace UUID")), List.of("workspaceId"))
            ),
            new ToolDefinition(
                    "search_tasks",
                    "List active tasks in an authorized workspace with optional nodeId, statusId, includeInbox, and limit (default 20, max 50).",
                    Set.of("read"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "nodeId", uuidProp("Optional knowledge node UUID filter"),
                                    "statusId", uuidProp("Optional workflow status UUID filter"),
                                    "includeInbox", Map.of("type", "boolean", "description", "Include unassigned Inbox tasks (default false)"),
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
                                    "title", Map.of("type", "string", "description", "Task title"),
                                    "description", Map.of("type", "string", "description", "Optional description"),
                                    "statusId", uuidProp("Optional workflow status UUID"),
                                    "sort", Map.of("type", "integer", "description", "Optional sort order")
                            ),
                            List.of("workspaceId", "title")
                    )
            ),
            new ToolDefinition(
                    "update_task",
                    "Update task title, description, statusId, or sort with optimistic locking (version required).",
                    Set.of("write"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version"),
                                    "title", Map.of("type", "string", "description", "Updated title"),
                                    "description", Map.of("type", "string", "description", "Updated description"),
                                    "statusId", uuidProp("Updated workflow status UUID"),
                                    "sort", Map.of("type", "integer", "description", "Updated sort order")
                            ),
                            List.of("workspaceId", "taskId", "version")
                    )
            ),
            new ToolDefinition(
                    "organize_task",
                    "Assign an Inbox task to a knowledge node, move a task across nodes, or change parentTaskId (version required).",
                    Set.of("organize"),
                    schema(
                            orderedMap(
                                    "workspaceId", uuidProp("Authorized workspace UUID"),
                                    "taskId", uuidProp("Task UUID"),
                                    "version", Map.of("type", "integer", "description", "Current optimistic lock version"),
                                    "nodeId", uuidProp("Target knowledge node UUID (or null for Inbox)"),
                                    "parentTaskId", uuidProp("Target parent task UUID (or null for top-level)"),
                                    "statusId", uuidProp("Optional workflow status UUID")
                            ),
                            List.of("workspaceId", "taskId", "version")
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
            )
    );

    private McpToolRegistry() {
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
