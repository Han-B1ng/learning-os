package com.learningos.mcp.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.learningos.activity.service.ActivityService;
import com.learningos.common.identity.RequestActor;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ForbiddenException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.graph.service.GraphService;
import com.learningos.graph.service.KnowledgeSearchService;
import com.learningos.graph.vo.WorkspaceGraphResponse;
import com.learningos.integration.dto.ArchiveTaskToNotionRequest;
import com.learningos.integration.service.NotionIntegrationService;
import com.learningos.knowledge.dto.CreateKnowledgeLinkRequest;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.dto.NodeVersionRequest;
import com.learningos.knowledge.dto.UpdateKnowledgeNodeRequest;
import com.learningos.knowledge.service.KnowledgeLinkService;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.mcp.protocol.McpToolRegistry;
import com.learningos.planning.dto.AttachTasksRequest;
import com.learningos.planning.dto.CreateCycleRequest;
import com.learningos.planning.dto.CreateMilestoneRequest;
import com.learningos.planning.dto.CreateReviewRecordRequest;
import com.learningos.planning.dto.RolloverCycleRequest;
import com.learningos.planning.dto.UpdateCycleRequest;
import com.learningos.planning.dto.UpdateMilestoneRequest;
import com.learningos.planning.service.CycleService;
import com.learningos.planning.service.MilestoneService;
import com.learningos.planning.service.ReviewRecordService;
import com.learningos.task.dto.AddTaskDependencyRequest;
import com.learningos.task.dto.CreateExternalResourceRequest;
import com.learningos.task.dto.CreateInboxTaskRequest;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.dto.OrganizeTaskRequest;
import com.learningos.task.dto.UpdateTaskRequest;
import com.learningos.task.service.ExternalResourceService;
import com.learningos.task.service.InboxService;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.service.WorkspaceService;
import jakarta.validation.Validator;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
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
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final TaskTemplateApi taskTemplateApi;
    private final NotionIntegrationService notionIntegrationService;
    private final ActivityService activityService;
    private final KnowledgeLinkService knowledgeLinkService;
    private final ExternalResourceService externalResourceService;
    private final CycleService cycleService;
    private final MilestoneService milestoneService;
    private final ReviewRecordService reviewRecordService;
    private static final List<String> SEARCH_TYPES = List.of("node", "task", "review", "resource");

    private final Validator validator;
    private final KnowledgeSearchService knowledgeSearch;
    private final McpKnowledgeContext knowledgeContext;
    private final McpKnowledgeWrites knowledgeWrites;

    public McpServerService(
            ObjectMapper objectMapper,
            WorkspaceService workspaceService,
            KnowledgeNodeService knowledgeNodeService,
            GraphService graphService,
            InboxService inboxService,
            TaskService taskService,
            WorkspaceAccessApi workspaceAccessApi,
            WorkflowStatusApi workflowStatusApi,
            TaskTemplateApi taskTemplateApi,
            NotionIntegrationService notionIntegrationService,
            ActivityService activityService,
            KnowledgeLinkService knowledgeLinkService,
            ExternalResourceService externalResourceService,
            CycleService cycleService,
            MilestoneService milestoneService,
            ReviewRecordService reviewRecordService,
            Validator validator,
            KnowledgeSearchService knowledgeSearch,
            McpKnowledgeContext knowledgeContext,
            McpKnowledgeWrites knowledgeWrites
    ) {
        this.objectMapper = objectMapper;
        this.workspaceService = workspaceService;
        this.knowledgeNodeService = knowledgeNodeService;
        this.graphService = graphService;
        this.inboxService = inboxService;
        this.taskService = taskService;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.taskTemplateApi = taskTemplateApi;
        this.notionIntegrationService = notionIntegrationService;
        this.activityService = activityService;
        this.knowledgeLinkService = knowledgeLinkService;
        this.externalResourceService = externalResourceService;
        this.cycleService = cycleService;
        this.milestoneService = milestoneService;
        this.reviewRecordService = reviewRecordService;
        this.validator = validator;
        this.knowledgeSearch = knowledgeSearch;
        this.knowledgeContext = knowledgeContext;
        this.knowledgeWrites = knowledgeWrites;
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
            Object payload = executeTool(toolName, args, actor);
            return jsonRpcResult(id, toolSuccess(payload));
        } catch (ResourceNotFoundException ex) {
            return jsonRpcResult(id, toolError("NOT_FOUND", "Resource not found or workspace not authorized"));
        } catch (ForbiddenException ex) {
            return jsonRpcResult(id, toolError("FORBIDDEN", ex.getMessage()));
        } catch (ConflictException | DuplicateKeyException | OptimisticLockingFailureException ex) {
            return jsonRpcResult(id, toolError("CONFLICT", ex.getMessage() != null ? ex.getMessage() : "Resource conflict"));
        } catch (IllegalArgumentException ex) {
            return jsonRpcResult(id, toolError("BAD_REQUEST", ex.getMessage()));
        }
    }

    private Object executeTool(String toolName, JsonNode args, RequestActor actor) {
        return switch (toolName) {
            case "search_knowledge" -> searchKnowledge(args);
            case "batch_get_knowledge" -> batchGetKnowledge(args);
            case "quick_record" -> quickRecord(args, actor);
            case "append_content" -> appendContent(args, actor);
            case "link_knowledge" -> linkKnowledge(args, actor);
            case "list_workspaces" -> workspaceService.listWorkspaces();
            case "list_workflow_statuses" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                workspaceAccessApi.requireWorkspaceRead(workspaceId, actor.user().id());
                yield workflowStatusApi.listByWorkspaceId(workspaceId);
            }
            case "list_activities" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                Integer limit = optionalInt(args, "limit");
                String entityType = optionalText(args, "entityType");
                if (entityType != null && !List.of("task", "knowledge_node").contains(entityType)) {
                    throw new IllegalArgumentException("entityType must be task or knowledge_node");
                }
                yield activityService.listActivities(
                        workspaceId,
                        limit == null ? null : Math.min(50, limit),
                        optionalText(args, "cursor"),
                        entityType,
                        optionalUuid(args, "entityId")
                );
            }
            case "get_knowledge_tree" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                boolean includeArchived = Boolean.TRUE.equals(optionalBoolean(args, "includeArchived"));
                if (Boolean.TRUE.equals(optionalBoolean(args, "compact"))) {
                    yield Map.of("workspaceId", workspaceId,
                            "tree", McpKnowledgeContext.outline(graphService.getWorkspaceStats(workspaceId, includeArchived)));
                }
                List<KnowledgeTreeNodeResponse> tree = knowledgeNodeService.getTree(workspaceId, includeArchived);
                WorkspaceGraphResponse graph = graphService.getWorkspaceGraph(workspaceId, includeArchived);
                Map<String, Object> combined = new LinkedHashMap<>();
                combined.put("workspaceId", workspaceId);
                combined.put("tree", tree);
                combined.put("nodeStats", graph.nodes());
                combined.put("links", graph.links());
                combined.put("statuses", workflowStatusApi.listByWorkspaceId(workspaceId));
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
                        workspaceId, nodeId, includeSubtree, statusId, priority, includeInbox, includeSnoozed,
                        optionalUuid(args, "assigneeUserId")
                );
                String query = optionalText(args, "query");
                Pattern match = query == null || query.isBlank() ? null : Pattern.compile(query.strip(),
                        Pattern.LITERAL | Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                if (match != null) {
                    tasks = tasks.stream().filter(task -> matches(match, task.identifier()) || matches(match, task.title())
                            || matches(match, task.description())).toList();
                }
                boolean truncated = tasks.size() > limit;
                List<TaskResponse> slice = truncated ? tasks.subList(0, limit) : tasks;
                List<?> items = Boolean.TRUE.equals(optionalBoolean(args, "compact"))
                        ? slice.stream().map(task -> compactTask(task, match)).toList() : slice;
                yield Map.of("items", items, "count", items.size(), "truncated", truncated);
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
                            optionalInt(args, "sort"),
                            optionalUuid(args, "assigneeUserId")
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
                            optionalLong(args, "version"),
                            optionalUuid(args, "assigneeUserId"),
                            optionalBoolean(args, "clearAssignee")
                    )
            );
            case "organize_task" -> taskService.organizeTask(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    new OrganizeTaskRequest(
                            optionalUuid(args, "nodeId"),
                            optionalUuid(args, "parentTaskId"),
                            optionalUuid(args, "statusId"),
                            optionalLong(args, "version")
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
            case "update_knowledge_node" -> knowledgeNodeService.updateNode(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "nodeId"),
                    validateNodeUpdate(new UpdateKnowledgeNodeRequest(
                            optionalText(args, "name"),
                            optionalText(args, "description"),
                            optionalText(args, "icon"),
                            optionalInt(args, "sort"),
                            optionalBoolean(args, "isFavorite"),
                            null, null, null,
                            optionalLong(args, "version")
                    ))
            );
            case "archive_knowledge_node" -> knowledgeNodeService.archiveNode(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "nodeId"),
                    new NodeVersionRequest(requireLong(args, "version"))
            );
            case "unarchive_knowledge_node" -> knowledgeNodeService.unarchiveNode(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "nodeId"),
                    new NodeVersionRequest(requireLong(args, "version"))
            );
            case "create_knowledge_link" -> knowledgeLinkService.createLink(
                    requireUuid(args, "workspaceId"),
                    new CreateKnowledgeLinkRequest(
                            requireUuid(args, "sourceNodeId"),
                            requireUuid(args, "targetNodeId")
                    )
            );
            case "add_task_dependency" -> taskService.addDependency(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    new AddTaskDependencyRequest(requireUuid(args, "blockerTaskId"))
            );
            case "link_task_node" -> taskService.addLinkedNode(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    new LinkTaskNodeRequest(requireUuid(args, "nodeId"))
            );
            case "add_external_resource" -> externalResourceService.createResource(
                    requireUuid(args, "workspaceId"),
                    validated(new CreateExternalResourceRequest(
                            optionalUuid(args, "nodeId"),
                            optionalUuid(args, "taskId"),
                            requireNonBlank(args, "title"),
                            requireNonBlank(args, "url"),
                            optionalText(args, "resourceType"),
                            optionalInt(args, "sort")
                    ))
            );
            case "add_progress_comment" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                UUID taskId = optionalUuid(args, "taskId");
                UUID nodeId = optionalUuid(args, "nodeId");
                if ((taskId != null) == (nodeId != null)) {
                    throw new IllegalArgumentException("Provide exactly one of taskId or nodeId");
                }
                String body = requireNonBlank(args, "body");
                yield taskId != null
                        ? taskService.addComment(workspaceId, taskId, body)
                        : knowledgeNodeService.addComment(workspaceId, nodeId, body);
            }
            case "list_planning_horizon" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                LocalDate dueBefore = optionalLocalDate(args, "dueBefore");
                Integer reviewLimit = optionalInt(args, "reviewLimit");
                int effectiveLimit = reviewLimit == null ? 20 : Math.max(1, Math.min(50, reviewLimit));
                Map<String, Object> horizon = new LinkedHashMap<>();
                horizon.put("workspaceId", workspaceId);
                horizon.put("cycles", cycleService.listCycles(workspaceId));
                horizon.put("milestones", milestoneService.listMilestones(workspaceId));
                horizon.put("reviews", reviewRecordService.listReviews(workspaceId, null, null, dueBefore, effectiveLimit));
                yield horizon;
            }
            case "manage_planning_item" -> handleManagePlanningItem(args);
            case "record_learning_review" -> reviewRecordService.createReview(
                    requireUuid(args, "workspaceId"),
                    validated(new CreateReviewRecordRequest(
                            optionalUuid(args, "nodeId"),
                            optionalUuid(args, "taskId"),
                            optionalText(args, "outcome"),
                            optionalText(args, "note"),
                            optionalLocalDate(args, "nextReviewDate")
                    ))
            );
            case "get_effective_node_workflow" -> {
                UUID workspaceId = requireUuid(args, "workspaceId");
                UUID nodeId = requireUuid(args, "nodeId");
                workspaceAccessApi.requireWorkspaceRead(workspaceId, actor.user().id());
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("workflow", workflowStatusApi.resolveEffectiveWorkflow(workspaceId, nodeId));
                result.put("templates", taskTemplateApi.listEffectiveForNode(workspaceId, nodeId));
                yield result;
            }
            case "archive_task_to_notion" -> notionIntegrationService.archiveTaskToNotion(
                    requireUuid(args, "workspaceId"),
                    requireUuid(args, "taskId"),
                    validated(new ArchiveTaskToNotionRequest(optionalText(args, "parentPageId")))
            );
            default -> throw new IllegalArgumentException("Unsupported tool: " + toolName);
        };
    }

    private Object handleManagePlanningItem(JsonNode args) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        String targetType = requireNonBlank(args, "targetType");
        String action = requireNonBlank(args, "action");

        if ("cycle".equals(targetType)) {
            return switch (action) {
                case "create" -> cycleService.createCycle(
                        workspaceId,
                        validated(new CreateCycleRequest(
                                requireNonBlank(args, "name"),
                                optionalText(args, "goal"),
                                requireLocalDate(args, "startDate"),
                                requireLocalDate(args, "endDate"),
                                optionalText(args, "status")
                        ))
                );
                case "update" -> cycleService.updateCycle(
                        workspaceId,
                        requireUuid(args, "itemId"),
                        validated(new UpdateCycleRequest(
                                optionalLong(args, "version"),
                                optionalText(args, "name"),
                                optionalText(args, "goal"),
                                optionalLocalDate(args, "startDate"),
                                optionalLocalDate(args, "endDate"),
                                optionalText(args, "status")
                        ))
                );
                case "attach_tasks" -> cycleService.attachTasks(
                        workspaceId,
                        requireUuid(args, "itemId"),
                        validated(new AttachTasksRequest(requireUuidList(args, "taskIds")))
                );
                case "detach_task" -> {
                    UUID cycleId = requireUuid(args, "itemId");
                    UUID taskId = requireUuid(args, "taskId");
                    cycleService.detachTask(workspaceId, cycleId, taskId);
                    yield Map.of("detached", true, "cycleId", cycleId, "taskId", taskId);
                }
                case "rollover" -> cycleService.rolloverCycle(
                        workspaceId,
                        requireUuid(args, "itemId"),
                        validated(new RolloverCycleRequest(
                                requireUuid(args, "targetCycleId"),
                                optionalBoolean(args, "markSourceCompleted")
                        ))
                );
                default -> throw new IllegalArgumentException("Unsupported cycle action: " + action);
            };
        }

        if ("milestone".equals(targetType)) {
            return switch (action) {
                case "create" -> milestoneService.createMilestone(
                        workspaceId,
                        validated(new CreateMilestoneRequest(
                                requireNonBlank(args, "name"),
                                optionalText(args, "goal"),
                                optionalLocalDate(args, "targetDate"),
                                optionalInt(args, "sort")
                        ))
                );
                case "update" -> milestoneService.updateMilestone(
                        workspaceId,
                        requireUuid(args, "itemId"),
                        validated(new UpdateMilestoneRequest(
                                optionalLong(args, "version"),
                                optionalText(args, "name"),
                                optionalText(args, "goal"),
                                optionalLocalDate(args, "targetDate"),
                                null,
                                optionalInt(args, "sort"),
                                optionalBoolean(args, "completed")
                        ))
                );
                case "attach_tasks" -> milestoneService.attachTasks(
                        workspaceId,
                        requireUuid(args, "itemId"),
                        validated(new AttachTasksRequest(requireUuidList(args, "taskIds")))
                );
                case "detach_task" -> {
                    UUID milestoneId = requireUuid(args, "itemId");
                    UUID taskId = requireUuid(args, "taskId");
                    milestoneService.detachTask(workspaceId, milestoneId, taskId);
                    yield Map.of("detached", true, "milestoneId", milestoneId, "taskId", taskId);
                }
                default -> throw new IllegalArgumentException("Unsupported milestone action: " + action);
            };
        }

        throw new IllegalArgumentException("targetType must be cycle or milestone");
    }

    private Object searchKnowledge(JsonNode args) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        String query = requireNonBlank(args, "query").strip();
        List<String> types = args.hasNonNull("types") ? textList(args, "types") : SEARCH_TYPES;
        if (!SEARCH_TYPES.containsAll(types)) {
            throw new IllegalArgumentException("types must contain node, task, review or resource");
        }
        Integer limit = optionalInt(args, "limit");
        if (limit != null && (limit < 1 || limit > 50)) {
            throw new IllegalArgumentException("limit must be between 1 and 50");
        }
        List<Map<String, Object>> results = knowledgeSearch.searchForMcp(workspaceId, query,
                types, optionalUuid(args, "nodeId"),
                Boolean.TRUE.equals(optionalBoolean(args, "includeSubtree")), limit == null ? 15 : limit);
        return Map.of("items", results, "count", results.size());
    }

    private Object batchGetKnowledge(JsonNode args) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        List<UUID> nodeIds = batchIds(args, "nodeIds");
        List<UUID> taskIds = batchIds(args, "taskIds");
        Set<String> include = args.hasNonNull("include") ? Set.copyOf(textList(args, "include")) : McpKnowledgeContext.SECTIONS;
        if (!McpKnowledgeContext.SECTIONS.containsAll(include)) {
            throw new IllegalArgumentException("Unknown include section");
        }
        return knowledgeContext.batch(workspaceId, nodeIds, taskIds, include);
    }

    private Object quickRecord(JsonNode args, RequestActor actor) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        UUID nodeId = actor.hasPermission("write") ? optionalUuid(args, "nodeId") : null;
        CreateTaskRequest request = validated(new CreateTaskRequest(nodeId, null, requireNonBlank(args, "title"),
                optionalText(args, "markdown"), null, optionalText(args, "priority"), null, null, null, null));
        List<String> urls = new ArrayList<>(new LinkedHashSet<>());
        Set<String> seenUrls = new LinkedHashSet<>();
        for (JsonNode item : array(args, "resources")) {
            if (!item.isTextual()) {
                throw new IllegalArgumentException("resources must contain strings");
            }
            String trimmed = item.textValue().strip();
            if (!trimmed.isEmpty()) {
                seenUrls.add(trimmed);
            }
        }
        urls.addAll(seenUrls);
        return knowledgeWrites.quickRecord(workspaceId, request, urls);
    }

    private Object appendContent(JsonNode args, RequestActor actor) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        UUID id = requireUuid(args, "targetId");
        String targetType = requireNonBlank(args, "targetType");
        boolean task = "task".equals(targetType);
        if (!task && !"knowledge_node".equals(targetType)) {
            throw new IllegalArgumentException("targetType must be task or knowledge_node");
        }
        String markdown = requireNonBlank(args, "markdown");
        String heading = optionalText(args, "heading");
        String content = heading == null || heading.isBlank() ? markdown : "### " + heading.strip() + "\n" + markdown;
        UUID statusId = optionalUuid(args, "statusId");
        if (statusId != null && !task) {
            throw new IllegalArgumentException("statusId is only valid for task");
        }
        if (!actor.hasPermission("write")) {
            var comment = task ? taskService.addComment(workspaceId, id, content)
                    : knowledgeNodeService.addComment(workspaceId, id, content);
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("id", id);
            fallback.put("commentId", comment.id());
            if (statusId != null) {
                fallback.put("statusSkipped", true);
            }
            return fallback;
        }
        if (task) {
            var updated = taskService.appendDescription(workspaceId, id, content, statusId);
            return appendSummary(id, updated.version(), updated.description());
        }
        var updated = knowledgeNodeService.appendDescription(workspaceId, id, content);
        return appendSummary(id, updated.version(), updated.description());
    }

    private Object linkKnowledge(JsonNode args, RequestActor actor) {
        UUID workspaceId = requireUuid(args, "workspaceId");
        List<McpKnowledgeWrites.Association> links = new ArrayList<>();
        addAssociations(links, args, "nodeLinks", McpKnowledgeWrites.AssociationType.NODE_LINK, "sourceNodeId", "targetNodeId");
        addAssociations(links, args, "taskNodes", McpKnowledgeWrites.AssociationType.TASK_NODE, "taskId", "nodeId");
        addAssociations(links, args, "taskDependencies", McpKnowledgeWrites.AssociationType.TASK_DEPENDENCY, "taskId", "blockerTaskId");
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, actor.user().id());
        return knowledgeWrites.linkKnowledge(workspaceId, links);
    }

    private static void addAssociations(List<McpKnowledgeWrites.Association> links, JsonNode args,
                                        String field, McpKnowledgeWrites.AssociationType type,
                                        String source, String target) {
        for (JsonNode item : array(args, field)) {
            links.add(new McpKnowledgeWrites.Association(type, requireUuid(item, source), requireUuid(item, target)));
        }
    }

    private static JsonNode array(JsonNode args, String field) {
        if (!args.hasNonNull(field)) {
            return JsonNodeFactory.instance.arrayNode();
        }
        JsonNode items = args.get(field);
        if (!items.isArray()) {
            throw new IllegalArgumentException(field + " must be an array");
        }
        return items;
    }

    private static List<String> textList(JsonNode args, String field) {
        List<String> values = new ArrayList<>();
        for (JsonNode item : array(args, field)) {
            if (!item.isTextual() || item.textValue().isBlank()) {
                throw new IllegalArgumentException(field + " must contain non-blank strings");
            }
            values.add(item.textValue());
        }
        return values;
    }

    private static List<UUID> batchIds(JsonNode args, String field) {
        JsonNode items = array(args, field);
        if (items.size() > 30) {
            throw new IllegalArgumentException(field + " accepts at most 30 IDs");
        }
        Set<UUID> ids = new LinkedHashSet<>();
        for (String item : textList(args, field)) {
            ids.add(UUID.fromString(item));
        }
        return List.copyOf(ids);
    }

    private static Map<String, Object> appendSummary(UUID id, Long version, String description) {
        return Map.of("id", id, "version", version, "updatedLength", description.codePointCount(0, description.length()));
    }

    private static boolean matches(Pattern query, String text) {
        return text != null && query.matcher(text).find();
    }

    private static Map<String, Object> compactTask(TaskResponse task, Pattern query) {
        Map<String, Object> result = McpKnowledgeContext.taskSummary(task);
        if (task.description() != null && !task.description().isBlank()) {
            String text = task.description();
            var match = query == null ? null : query.matcher(text);
            int start = match != null && match.find() ? Math.max(0, text.codePointCount(0, match.start()) - 48) : 0;
            int end = Math.min(start + 158, text.codePointCount(0, text.length()));
            int endOffset = text.offsetByCodePoints(0, end);
            result.put("excerpt", (start > 0 ? "…" : "") + text.substring(text.offsetByCodePoints(0, start), endOffset)
                    + (endOffset < text.length() ? "…" : ""));
        }
        return result;
    }

    private UpdateKnowledgeNodeRequest validateNodeUpdate(UpdateKnowledgeNodeRequest request) {
        for (String field : List.of("name", "icon")) {
            var violations = validator.validateProperty(request, field);
            if (!violations.isEmpty()) {
                throw new IllegalArgumentException(violations.iterator().next().getMessage());
            }
        }
        return request;
    }

    private <T> T validated(T input) {
        var violations = validator.validate(input);
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException(violations.iterator().next().getMessage());
        }
        return input;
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
        String value = optionalText(args, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    private static String optionalText(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        JsonNode value = args.get(field);
        if (!value.isTextual()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return value.textValue();
    }

    private static Integer optionalInt(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        JsonNode value = args.get(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return value.intValue();
    }

    private static Boolean optionalBoolean(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        JsonNode value = args.get(field);
        if (!value.isBoolean()) {
            throw new IllegalArgumentException(field + " must be a boolean");
        }
        return value.booleanValue();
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
        if (args == null || !args.hasNonNull(field)) {
            throw new IllegalArgumentException(field + " is required");
        }
        JsonNode value = args.get(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return value.longValue();
    }

    private static Long optionalLong(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field)) {
            return null;
        }
        JsonNode value = args.get(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return value.longValue();
    }

    private static LocalDate requireLocalDate(JsonNode args, String field) {
        LocalDate parsed = optionalLocalDate(args, field);
        if (parsed == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return parsed;
    }

    private static List<UUID> requireUuidList(JsonNode args, String field) {
        if (args == null || !args.hasNonNull(field) || !args.get(field).isArray()) {
            throw new IllegalArgumentException(field + " must be a non-empty array of UUIDs");
        }
        java.util.ArrayList<UUID> result = new java.util.ArrayList<>();
        for (JsonNode item : args.get(field)) {
            if (item == null || !item.isTextual()) {
                throw new IllegalArgumentException(field + " items must be valid UUID strings");
            }
            try {
                result.add(UUID.fromString(item.asText()));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(field + " contains invalid UUID: " + item.asText());
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be empty");
        }
        return result;
    }
}
