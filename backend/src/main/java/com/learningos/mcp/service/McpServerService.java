package com.learningos.mcp.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.common.identity.RequestActor;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.graph.service.GraphService;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.mcp.protocol.McpToolRegistry;
import com.learningos.task.dto.CreateInboxTaskRequest;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.service.InboxService;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workspace.service.WorkspaceService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Thin MCP Streamable HTTP (JSON-RPC 2.0) adapter that dynamically filters tools by connection permissions
 * and delegates 100% of business logic to existing Java Services.
 */
@Service
public class McpServerService {

    private static final String PROTOCOL_VERSION = "2025-03-26";
    private static final int DEFAULT_TASK_LIMIT = 20;
    private static final int MAX_TASK_LIMIT = 50;

    private final ObjectMapper objectMapper;
    private final WorkspaceService workspaceService;
    private final KnowledgeNodeService knowledgeNodeService;
    private final GraphService graphService;
    private final InboxService inboxService;
    private final TaskService taskService;

    public McpServerService(
            ObjectMapper objectMapper,
            WorkspaceService workspaceService,
            KnowledgeNodeService knowledgeNodeService,
            GraphService graphService,
            InboxService inboxService,
            TaskService taskService
    ) {
        this.objectMapper = objectMapper;
        this.workspaceService = workspaceService;
        this.knowledgeNodeService = knowledgeNodeService;
        this.graphService = graphService;
        this.inboxService = inboxService;
        this.taskService = taskService;
    }

    /**
     * Dispatches a JSON-RPC 2.0 request. Returns {@code null} for notifications (HTTP 202 Accepted).
     */
    public Map<String, Object> handleRequest(JsonNode request, RequestActor actor) {
        if (request == null || !request.isObject()) {
            return jsonRpcError(null, -32600, "Invalid Request");
        }
        String method = request.path("method").asText(null);
        JsonNode idNode = request.get("id");
        Object id = idNode == null || idNode.isNull() ? null : objectMapper.convertValue(idNode, Object.class);
        JsonNode params = request.path("params");

        if (method == null || method.isBlank()) {
            return jsonRpcError(id, -32600, "Missing method");
        }

        // JSON-RPC notifications (no response body)
        if ("notifications/initialized".equals(method) || id == null) {
            return null;
        }

        return switch (method) {
            case "initialize" -> jsonRpcResult(id, handleInitialize());
            case "ping" -> jsonRpcResult(id, Map.of());
            case "tools/list" -> jsonRpcResult(id, handleToolsList(actor));
            case "tools/call" -> handleToolsCall(id, params, actor);
            default -> jsonRpcError(id, -32601, "Method not found: " + method);
        };
    }

    private Map<String, Object> handleInitialize() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", PROTOCOL_VERSION);
        result.put("capabilities", Map.of("tools", Map.of()));
        result.put("serverInfo", Map.of("name", "learning-os-mcp", "version", "0.1.0"));
        return result;
    }

    private Map<String, Object> handleToolsList(RequestActor actor) {
        List<Map<String, Object>> tools = McpToolRegistry.listAllowedTools(actor).stream()
                .map(McpToolRegistry.ToolDefinition::toMcpWireFormat)
                .toList();
        return Map.of("tools", tools);
    }

    private Map<String, Object> handleToolsCall(Object id, JsonNode params, RequestActor actor) {
        String toolName = params.path("name").asText(null);
        JsonNode args = params.path("arguments");
        if (toolName == null || toolName.isBlank()) {
            return jsonRpcError(id, -32602, "Missing tool name");
        }

        McpToolRegistry.ToolDefinition tool = McpToolRegistry.findByName(toolName).orElse(null);
        if (tool == null) {
            return jsonRpcError(id, -32602, "Unknown tool: " + toolName);
        }
        if (!tool.isAllowedFor(actor)) {
            return jsonRpcError(id, -32003, "Permission denied for tool: " + toolName);
        }

        try {
            Object payload = executeTool(toolName, args);
            return jsonRpcResult(id, toolSuccess(payload));
        } catch (ResourceNotFoundException ex) {
            return jsonRpcResult(id, toolError("NOT_FOUND", "Resource not found or workspace not authorized"));
        } catch (ConflictException ex) {
            return jsonRpcResult(id, toolError("CONFLICT", ex.getMessage() + " (re-read latest version and retry)"));
        } catch (IllegalArgumentException ex) {
            return jsonRpcResult(id, toolError("BAD_REQUEST", ex.getMessage()));
        }
    }

    private Object executeTool(String toolName, JsonNode args) {
        return switch (toolName) {
            case "list_workspaces" -> workspaceService.listWorkspaces();
            case "get_knowledge_tree" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                List<KnowledgeTreeNodeResponse> tree = knowledgeNodeService.getTree(workspaceId);
                WorkspaceGraphResponse graph = graphService.getWorkspaceGraph(workspaceId);
                Map<String, Object> combined = new LinkedHashMap<>();
                combined.put("workspaceId", workspaceId);
                combined.put("tree", tree);
                combined.put("nodeStats", graph.nodes());
                combined.put("links", graph.links());
                yield combined;
            }
            case "get_local_graph" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                UUID nodeId = requireUuid(args, "nodeId");
                int depth = args != null && args.hasNonNull("depth") ? args.get("depth").asInt() : 1;
                yield graphService.getLocalGraph(workspaceId, nodeId, depth);
            }
            case "search_tasks" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                UUID nodeId = optionalUuid(args, "nodeId");
                boolean includeSubtree = args != null && args.path("includeSubtree").asBoolean(false);
                UUID statusId = optionalUuid(args, "statusId");
                String priority = optionalText(args, "priority");
                boolean includeInbox = args != null && args.path("includeInbox").asBoolean(false);
                boolean includeSnoozed = args != null && args.path("includeSnoozed").asBoolean(false);
                int limit = args != null && args.hasNonNull("limit")
                        ? Math.max(1, Math.min(MAX_TASK_LIMIT, args.get("limit").asInt()))
                        : DEFAULT_TASK_LIMIT;
                List<TaskResponse> tasks = taskService.listTasks(
                        workspaceId, nodeId, includeSubtree, statusId, priority, includeInbox, includeSnoozed
                );
                boolean truncated = tasks.size() > limit;
                List<TaskResponse> slice = truncated ? tasks.subList(0, limit) : tasks;
                yield Map.of("items", slice, "count", slice.size(), "truncated", truncated);
            }
            case "get_task_detail" -> taskService.getTaskDetail(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId")
            );
            case "capture_inbox" -> inboxService.captureToInbox(
                    requireUuid(args, "workspaceId"),
                    new CreateInboxTaskRequest(requireNonBlank(args, "title"), optionalText(args, "description"))
            );
            case "create_task" -> taskService.createTask(
                    requireUuid(args, "workspaceId"),
                    new CreateTaskRequest(
                            optionalUuid(args, "nodeId"),
                            optionalUuid(args, "parentTaskId"),
                            requireNonBlank(args, "title"),
                            optionalText(args, "description"),
                            optionalUuid(args, "statusId"),
                            optionalText(args, "priority"),
                            optionalLocalDate(args, "startDate"),
                            optionalLocalDate(args, "dueDate"),
                            optionalInstant(args, "snoozedUntil"),
                            optionalInt(args, "sort")
                    )
            );
            case "update_task" -> taskService.updateTask(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    new UpdateTaskRequest(
                            optionalText(args, "title"),
                            optionalText(args, "description"),
                            optionalUuid(args, "statusId"),
                            optionalText(args, "priority"),
                            optionalLocalDate(args, "startDate"),
                            optionalLocalDate(args, "dueDate"),
                            optionalInstant(args, "snoozedUntil"),
                            optionalBoolean(args, "clearSnooze"),
                            optionalInt(args, "sort"),
                            requireLong(args, "version")
                    )
            );
            case "organize_task" -> taskService.organizeTask(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    new OrganizeTaskRequest(
                            optionalUuid(args, "nodeId"),
                            optionalUuid(args, "parentTaskId"),
                            optionalUuid(args, "statusId"),
                            requireLong(args, "version")
                    )
            );
            case "create_knowledge_node" -> knowledgeNodeService.createNode(
                    requireUuid(args, "workspaceId"),
                    new CreateKnowledgeNodeRequest(
                            optionalUuid(args, "parentId"),
                            requireNonBlank(args, "name"),
                            optionalText(args, "description"),
                            optionalText(args, "icon"),
                            optionalInt(args, "sort")
                    )
            );
            case "move_knowledge_node" -> knowledgeNodeService.moveNode(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "nodeId"),
                    new MoveKnowledgeNodeRequest(
                            optionalUuid(args, "parentId"),
                            optionalInt(args, "sort"),
                            requireLong(args, "version")
                    )
            );
            default -> throw new IllegalArgumentException("Unsupported tool: " + toolName);
        };
    }

    private Map<String, Object> toolSuccess(Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            return Map.of(
                    "content", List.of(Map.of("type", "text", "text", json)),
                    "isError", false
            );
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize MCP tool result", e);
        }
    }

    private Map<String, Object> toolError(String code, String message) {
        try {
            String json = objectMapper.writeValueAsString(Map.of("error", code, "message", message));
            return Map.of(
                    "content", List.of(Map.of("type", "text", "text", json)),
                    "isError", true
            );
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize MCP tool error", e);
        }
    }

    private Map<String, Object> jsonRpcResult(Object id, Object result) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jsonrpc", "2.0");
        map.put("id", id);
        map.put("result", result);
        return map;
    }

    private Map<String, Object> jsonRpcError(Object id, int code, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("jsonrpc", "2.0");
        map.put("id", id);
        map.put("error", Map.of("code", code, "message", message));
        return map;
    }

    private static UUID requireUuid(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            throw new IllegalArgumentException(field + " is required");
        }
        try {
            return UUID.fromString(args.get(field).asText());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(field + " must be a valid UUID");
        }
    }

    private static UUID optionalUuid(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        String text = args.get(field).asText();
        if (text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(field + " must be a valid UUID");
        }
    }

    private static String requireNonBlank(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field) || args.get(field).asText().isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return args.get(field).asText();
    }

    private static String optionalText(JsonNode args, String field) {
        return args != null && args.hasNonNull(field) ? args.get(field).asText() : null;
    }

    private static Integer optionalInt(JsonNode args, String field) {
        return args != null && args.hasNonNull(field) ? args.get(field).asInt() : null;
    }

    private static Boolean optionalBoolean(JsonNode args, String field) {
        return args != null && args.hasNonNull(field) ? args.get(field).asBoolean() : null;
    }

    private static LocalDate optionalLocalDate(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        String text = args.get(field).asText();
        if (text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(field + " must be a valid ISO date (YYYY-MM-DD)");
        }
    }

    private static Instant optionalInstant(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        String text = args.get(field).asText();
        if (text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(field + " must be a valid ISO-8601 UTC timestamp");
        }
    }

    private static long requireLong(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field) || !args.get(field).isNumber()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return args.get(field).asLong();
    }
}
