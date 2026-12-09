package com.learningos.workflow.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.task.api.TaskWorkflowMigrationApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import com.learningos.workflow.dto.CreateNodeWorkflowOverrideRequest;
import com.learningos.workflow.dto.UpdateWorkflowStatusRequest;
import com.learningos.workflow.dto.WorkflowStatusSeedItem;
import com.learningos.workflow.entity.WorkflowStatusEntity;
import com.learningos.workflow.mapper.WorkflowStatusMapper;
import com.learningos.workflow.vo.EffectiveWorkflowResponse;
import com.learningos.workflow.vo.WorkflowMigrationMappingItem;
import com.learningos.workflow.vo.WorkflowMigrationPreviewResponse;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class WorkflowStatusServiceImpl implements WorkflowStatusApi {

    private static final Set<String> REQUIRED_CATEGORIES = Set.of(
            "backlog", "todo", "in_progress", "review", "done", "canceled"
    );

    private record DefaultStatusSeed(String name, String color, String category, int sort, boolean isDefault) {
    }

    private static final List<DefaultStatusSeed> DEFAULT_SEEDS = List.of(
            new DefaultStatusSeed("Backlog", "#94a3b8", "backlog", 0, true),
            new DefaultStatusSeed("Todo", "#64748b", "todo", 1, false),
            new DefaultStatusSeed("In Progress", "#3b82f6", "in_progress", 2, false),
            new DefaultStatusSeed("Review", "#a855f7", "review", 3, false),
            new DefaultStatusSeed("Done", "#22c55e", "done", 4, false),
            new DefaultStatusSeed("Canceled", "#ef4444", "canceled", 5, false)
    );

    private final WorkflowStatusMapper workflowStatusMapper;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final TaskWorkflowMigrationApi taskWorkflowMigrationApi;
    private final ApplicationEventPublisher eventPublisher;

    public WorkflowStatusServiceImpl(
            WorkflowStatusMapper workflowStatusMapper,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            TaskWorkflowMigrationApi taskWorkflowMigrationApi,
            ApplicationEventPublisher eventPublisher
    ) {
        this.workflowStatusMapper = workflowStatusMapper;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.taskWorkflowMigrationApi = taskWorkflowMigrationApi;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public List<WorkflowStatusView> seedDefaultStatuses(UUID workspaceId) {
        List<WorkflowStatusView> created = new ArrayList<>(DEFAULT_SEEDS.size());
        for (DefaultStatusSeed seed : DEFAULT_SEEDS) {
            WorkflowStatusEntity entity = new WorkflowStatusEntity();
            entity.setWorkspaceId(workspaceId);
            entity.setScopeNodeId(null);
            entity.setName(seed.name());
            entity.setColor(seed.color());
            entity.setCategory(seed.category());
            entity.setSort(seed.sort());
            entity.setIsDefault(seed.isDefault());
            workflowStatusMapper.insert(entity);
            created.add(toView(entity));
        }
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "workflow_status", null, "workflow_status.seeded"));
        return created;
    }

    @Override
    public UUID resolveInboxStatusId(UUID workspaceId) {
        List<WorkflowStatusEntity> statuses = workflowStatusMapper.findWorkspaceDefaultOrdered(workspaceId);
        return pickInboxStatusId(statuses);
    }

    @Override
    public UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId) {
        return resolveAssignedTaskDefaultStatusId(workspaceId, null);
    }

    @Override
    public UUID resolveAssignedTaskDefaultStatusId(UUID workspaceId, UUID nodeId) {
        List<WorkflowStatusEntity> statuses = nodeId == null
                ? workflowStatusMapper.findWorkspaceDefaultOrdered(workspaceId)
                : resolveEffectiveEntities(workspaceId, nodeId, false).statuses();
        for (WorkflowStatusEntity status : statuses) {
            if ("todo".equals(status.getCategory())) {
                return status.getId();
            }
        }
        return pickInboxStatusId(statuses);
    }

    @Override
    public UUID alignStatusIdToNodeScope(UUID workspaceId, UUID statusId, UUID targetNodeId) {
        WorkflowStatusEntity source = workflowStatusMapper.findByIdAndWorkspace(statusId, workspaceId);
        if (source == null) {
            throw new ResourceNotFoundException("Workflow status not found in workspace");
        }
        List<WorkflowStatusEntity> targetStatuses = targetNodeId == null
                ? workflowStatusMapper.findWorkspaceDefaultOrdered(workspaceId)
                : resolveEffectiveEntities(workspaceId, targetNodeId, false).statuses();
        for (WorkflowStatusEntity candidate : targetStatuses) {
            if (candidate.getId().equals(statusId)) {
                return statusId;
            }
        }
        return findMatchingStatusByCategory(targetStatuses, source.getCategory()).getId();
    }

    @Override
    public void requireStatusInWorkspace(UUID statusId, UUID workspaceId) {
        if (workflowStatusMapper.findByIdAndWorkspace(statusId, workspaceId) == null) {
            throw new ResourceNotFoundException("Workflow status not found in workspace");
        }
    }

    @Override
    public WorkflowStatusView findStatusById(UUID workspaceId, UUID statusId) {
        WorkflowStatusEntity entity = workflowStatusMapper.findByIdAndWorkspace(statusId, workspaceId);
        return entity != null ? toView(entity) : null;
    }

    @Override
    public List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId) {
        return listByWorkspaceId(workspaceId, false);
    }

    @Override
    public List<WorkflowStatusView> listByWorkspaceId(UUID workspaceId, boolean includeAllScopes) {
        List<WorkflowStatusEntity> entities = includeAllScopes
                ? workflowStatusMapper.findAllByWorkspaceOrdered(workspaceId)
                : workflowStatusMapper.findWorkspaceDefaultOrdered(workspaceId);
        return entities.stream().map(this::toView).toList();
    }

    @Override
    public EffectiveWorkflowResponse resolveEffectiveWorkflow(UUID workspaceId, UUID nodeId) {
        ResolvedScope resolved = resolveEffectiveEntities(workspaceId, nodeId, false);
        return toEffectiveResponse(nodeId, resolved);
    }

    @Transactional
    public EffectiveWorkflowResponse createNodeWorkflowOverride(
            UUID workspaceId,
            UUID nodeId,
            CreateNodeWorkflowOverrideRequest request
    ) {
        knowledgeNodeAccessApi.requireActiveNodeInWorkspace(nodeId, workspaceId);
        List<WorkflowStatusEntity> existingDirect = workflowStatusMapper.findByWorkspaceAndScopeOrdered(workspaceId, nodeId);
        if (!existingDirect.isEmpty()) {
            throw new ConflictException("Knowledge node already has a direct workflow override");
        }

        ResolvedScope currentEffective = resolveEffectiveEntities(workspaceId, nodeId, false);
        List<DefaultStatusSeed> seeds = buildOverrideSeeds(request, currentEffective.statuses());

        List<WorkflowStatusEntity> createdEntities = new ArrayList<>(seeds.size());
        for (DefaultStatusSeed seed : seeds) {
            WorkflowStatusEntity entity = new WorkflowStatusEntity();
            entity.setWorkspaceId(workspaceId);
            entity.setScopeNodeId(nodeId);
            entity.setName(seed.name());
            entity.setColor(seed.color());
            entity.setCategory(seed.category());
            entity.setSort(seed.sort());
            entity.setIsDefault(seed.isDefault());
            workflowStatusMapper.insert(entity);
            createdEntities.add(entity);
        }

        Set<UUID> otherOverrides = new HashSet<>(workflowStatusMapper.findDistinctScopeNodeIds(workspaceId));
        otherOverrides.remove(nodeId);
        List<UUID> governedNodeIds = knowledgeNodeAccessApi.findDirectlyGovernedSubtreeNodeIds(
                workspaceId, nodeId, otherOverrides);

        Map<UUID, UUID> statusMapping = buildWorkspaceCategoryMappingToTarget(
                workflowStatusMapper.findAllByWorkspaceOrdered(workspaceId),
                createdEntities,
                nodeId
        );
        taskWorkflowMigrationApi.migrateTaskStatusesInNodes(workspaceId, governedNodeIds, statusMapping);

        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "workflow_status", nodeId, "workflow_status.override_created"));

        List<KnowledgeNodeAccessApi.NodeAncestor> chain = knowledgeNodeAccessApi.findAncestorChain(workspaceId, nodeId);
        String nodeName = chain.isEmpty() ? null : chain.get(0).name();
        return new EffectiveWorkflowResponse(
                nodeId,
                true,
                nodeId,
                nodeName,
                createdEntities.stream().map(this::toResponse).toList()
        );
    }

    @Transactional
    public WorkflowStatusResponse updateWorkflowStatus(
            UUID workspaceId,
            UUID statusId,
            UpdateWorkflowStatusRequest request
    ) {
        WorkflowStatusEntity existing = workflowStatusMapper.findByIdAndWorkspace(statusId, workspaceId);
        if (existing == null) {
            throw new ResourceNotFoundException("Workflow status not found in workspace");
        }
        String name = existing.getName();
        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("name must not be blank");
            }
            name = trimmed;
        }
        String color = existing.getColor();
        if (request.color() != null) {
            String trimmed = request.color().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("color must not be blank");
            }
            color = trimmed;
        }
        int sort = request.sort() != null ? request.sort() : existing.getSort();

        workflowStatusMapper.updateNameColorSort(statusId, workspaceId, name, color, sort, Instant.now());
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "workflow_status", statusId, "workflow_status.updated"));
        return toResponse(workflowStatusMapper.findByIdAndWorkspace(statusId, workspaceId));
    }

    public WorkflowMigrationPreviewResponse previewWorkflowMigration(
            UUID workspaceId,
            UUID nodeId,
            UUID targetNodeId
    ) {
        knowledgeNodeAccessApi.requireActiveNodeInWorkspace(nodeId, workspaceId);
        ResolvedScope sourceScope = resolveEffectiveEntities(workspaceId, nodeId, false);
        ResolvedScope targetScope;
        if (targetNodeId != null) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(targetNodeId, workspaceId);
            targetScope = resolveEffectiveEntities(workspaceId, targetNodeId, false);
        } else {
            targetScope = resolveEffectiveEntities(workspaceId, nodeId, true);
        }

        Set<UUID> otherOverrides = new HashSet<>(workflowStatusMapper.findDistinctScopeNodeIds(workspaceId));
        otherOverrides.remove(nodeId);
        List<UUID> governedNodeIds = knowledgeNodeAccessApi.findDirectlyGovernedSubtreeNodeIds(
                workspaceId, nodeId, otherOverrides);
        Map<UUID, Long> taskCountsByStatusId = taskWorkflowMigrationApi.countTasksByStatusIdInNodes(
                workspaceId, governedNodeIds);

        List<WorkflowMigrationMappingItem> mappings = new ArrayList<>();
        long affectedTaskCount = 0;
        for (WorkflowStatusEntity fromStatus : sourceScope.statuses()) {
            WorkflowStatusEntity toStatus = findMatchingStatusByCategory(targetScope.statuses(), fromStatus.getCategory());
            long count = taskCountsByStatusId.getOrDefault(fromStatus.getId(), 0L);
            if (!fromStatus.getId().equals(toStatus.getId())) {
                affectedTaskCount += count;
            }
            mappings.add(new WorkflowMigrationMappingItem(
                    fromStatus.getCategory(),
                    fromStatus.getId(),
                    fromStatus.getName(),
                    toStatus.getId(),
                    toStatus.getName(),
                    count
            ));
        }

        return new WorkflowMigrationPreviewResponse(
                sourceScope.effectiveScopeNodeId(),
                targetScope.effectiveScopeNodeId(),
                targetScope.effectiveScopeNodeName(),
                affectedTaskCount,
                mappings
        );
    }

    @Transactional
    public EffectiveWorkflowResponse deleteNodeWorkflowOverride(UUID workspaceId, UUID nodeId) {
        knowledgeNodeAccessApi.requireActiveNodeInWorkspace(nodeId, workspaceId);
        List<WorkflowStatusEntity> existingDirect = workflowStatusMapper.findByWorkspaceAndScopeOrdered(workspaceId, nodeId);
        if (existingDirect.isEmpty()) {
            throw new ResourceNotFoundException("Knowledge node does not have a direct workflow override");
        }

        ResolvedScope fallbackScope = resolveEffectiveEntities(workspaceId, nodeId, true);
        Set<UUID> otherOverrides = new HashSet<>(workflowStatusMapper.findDistinctScopeNodeIds(workspaceId));
        otherOverrides.remove(nodeId);
        List<UUID> governedNodeIds = knowledgeNodeAccessApi.findDirectlyGovernedSubtreeNodeIds(
                workspaceId, nodeId, otherOverrides);

        Map<UUID, UUID> statusMapping = new LinkedHashMap<>();
        for (WorkflowStatusEntity oldStatus : existingDirect) {
            WorkflowStatusEntity fallbackStatus = findMatchingStatusByCategory(
                    fallbackScope.statuses(), oldStatus.getCategory());
            statusMapping.put(oldStatus.getId(), fallbackStatus.getId());
        }

        taskWorkflowMigrationApi.migrateTaskStatusesInNodes(workspaceId, governedNodeIds, statusMapping);
        workflowStatusMapper.deleteByWorkspaceAndScopeNode(workspaceId, nodeId);

        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "workflow_status", nodeId, "workflow_status.override_deleted"));

        return toEffectiveResponse(nodeId, fallbackScope);
    }

    private record ResolvedScope(
            UUID effectiveScopeNodeId,
            String effectiveScopeNodeName,
            List<WorkflowStatusEntity> statuses
    ) {
    }

    private ResolvedScope resolveEffectiveEntities(UUID workspaceId, UUID nodeId, boolean skipSelf) {
        List<KnowledgeNodeAccessApi.NodeAncestor> chain = knowledgeNodeAccessApi.findAncestorChain(workspaceId, nodeId);
        Set<UUID> overrideNodeIds = new HashSet<>(workflowStatusMapper.findDistinctScopeNodeIds(workspaceId));
        for (int i = skipSelf ? 1 : 0; i < chain.size(); i++) {
            KnowledgeNodeAccessApi.NodeAncestor ancestor = chain.get(i);
            if (overrideNodeIds.contains(ancestor.id())) {
                List<WorkflowStatusEntity> scoped = workflowStatusMapper.findByWorkspaceAndScopeOrdered(
                        workspaceId, ancestor.id());
                if (!scoped.isEmpty()) {
                    return new ResolvedScope(ancestor.id(), ancestor.name(), scoped);
                }
            }
        }
        List<WorkflowStatusEntity> defaults = workflowStatusMapper.findWorkspaceDefaultOrdered(workspaceId);
        return new ResolvedScope(null, null, defaults);
    }

    private List<DefaultStatusSeed> buildOverrideSeeds(
            CreateNodeWorkflowOverrideRequest request,
            List<WorkflowStatusEntity> currentEffective
    ) {
        if (request == null || request.statuses() == null || request.statuses().isEmpty()) {
            List<DefaultStatusSeed> cloned = new ArrayList<>(currentEffective.size());
            boolean hasDefault = false;
            for (WorkflowStatusEntity status : currentEffective) {
                boolean isDef = Boolean.TRUE.equals(status.getIsDefault()) && !hasDefault;
                if (isDef) {
                    hasDefault = true;
                }
                cloned.add(new DefaultStatusSeed(
                        status.getName(),
                        status.getColor(),
                        status.getCategory(),
                        status.getSort() != null ? status.getSort() : 0,
                        isDef
                ));
            }
            if (!hasDefault && !cloned.isEmpty()) {
                DefaultStatusSeed first = cloned.get(0);
                cloned.set(0, new DefaultStatusSeed(first.name(), first.color(), first.category(), first.sort(), true));
            }
            return cloned;
        }

        Set<String> seenCategories = new HashSet<>();
        int defaultCount = 0;
        List<DefaultStatusSeed> parsed = new ArrayList<>(request.statuses().size());
        int idx = 0;
        for (WorkflowStatusSeedItem item : request.statuses()) {
            String category = item.category().trim().toLowerCase(Locale.ROOT);
            if (!REQUIRED_CATEGORIES.contains(category)) {
                throw new IllegalArgumentException("Invalid workflow status category: " + item.category());
            }
            seenCategories.add(category);
            boolean isDef = Boolean.TRUE.equals(item.isDefault());
            if (isDef) {
                defaultCount++;
            }
            parsed.add(new DefaultStatusSeed(
                    item.name().trim(),
                    item.color().trim(),
                    category,
                    item.sort() != null ? item.sort() : idx,
                    isDef
            ));
            idx++;
        }

        if (!seenCategories.containsAll(REQUIRED_CATEGORIES)) {
            throw new IllegalArgumentException(
                    "Node workflow override must include all 6 required categories: " + REQUIRED_CATEGORIES);
        }
        if (defaultCount > 1) {
            throw new IllegalArgumentException("At most one workflow status may be marked as isDefault");
        }
        if (defaultCount == 0) {
            boolean assigned = false;
            for (int i = 0; i < parsed.size(); i++) {
                DefaultStatusSeed s = parsed.get(i);
                if ("backlog".equals(s.category())) {
                    parsed.set(i, new DefaultStatusSeed(s.name(), s.color(), s.category(), s.sort(), true));
                    assigned = true;
                    break;
                }
            }
            if (!assigned && !parsed.isEmpty()) {
                DefaultStatusSeed s = parsed.get(0);
                parsed.set(0, new DefaultStatusSeed(s.name(), s.color(), s.category(), s.sort(), true));
            }
        }
        return parsed;
    }

    private Map<UUID, UUID> buildWorkspaceCategoryMappingToTarget(
            List<WorkflowStatusEntity> allWorkspaceStatuses,
            List<WorkflowStatusEntity> targetStatuses,
            UUID targetScopeNodeId
    ) {
        Map<UUID, UUID> mapping = new LinkedHashMap<>();
        for (WorkflowStatusEntity status : allWorkspaceStatuses) {
            if (Objects.equals(status.getScopeNodeId(), targetScopeNodeId)) {
                continue;
            }
            WorkflowStatusEntity target = findMatchingStatusByCategory(targetStatuses, status.getCategory());
            mapping.put(status.getId(), target.getId());
        }
        return mapping;
    }

    private WorkflowStatusEntity findMatchingStatusByCategory(
            List<WorkflowStatusEntity> candidates,
            String category
    ) {
        for (WorkflowStatusEntity candidate : candidates) {
            if (Objects.equals(candidate.getCategory(), category)) {
                return candidate;
            }
        }
        for (WorkflowStatusEntity candidate : candidates) {
            if (Boolean.TRUE.equals(candidate.getIsDefault())) {
                return candidate;
            }
        }
        if (!candidates.isEmpty()) {
            return candidates.get(0);
        }
        throw new IllegalStateException("Target workflow scope has no statuses configured");
    }

    private UUID pickInboxStatusId(List<WorkflowStatusEntity> statuses) {
        for (WorkflowStatusEntity status : statuses) {
            if (Boolean.TRUE.equals(status.getIsDefault()) && "backlog".equals(status.getCategory())) {
                return status.getId();
            }
        }
        for (WorkflowStatusEntity status : statuses) {
            if ("backlog".equals(status.getCategory())) {
                return status.getId();
            }
        }
        for (WorkflowStatusEntity status : statuses) {
            if (Boolean.TRUE.equals(status.getIsDefault())) {
                return status.getId();
            }
        }
        throw new IllegalStateException("Workspace has no workflow statuses configured");
    }

    private EffectiveWorkflowResponse toEffectiveResponse(UUID nodeId, ResolvedScope resolved) {
        return new EffectiveWorkflowResponse(
                nodeId,
                Objects.equals(nodeId, resolved.effectiveScopeNodeId()),
                resolved.effectiveScopeNodeId(),
                resolved.effectiveScopeNodeName(),
                resolved.statuses().stream().map(this::toResponse).toList()
        );
    }

    private WorkflowStatusView toView(WorkflowStatusEntity entity) {
        return new WorkflowStatusView(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getScopeNodeId(),
                entity.getName(),
                entity.getColor(),
                entity.getCategory(),
                entity.getSort(),
                Boolean.TRUE.equals(entity.getIsDefault())
        );
    }

    private WorkflowStatusResponse toResponse(WorkflowStatusEntity entity) {
        return new WorkflowStatusResponse(
                entity.getId(),
                entity.getScopeNodeId(),
                entity.getName(),
                entity.getColor(),
                entity.getCategory(),
                entity.getSort(),
                Boolean.TRUE.equals(entity.getIsDefault())
        );
    }
}
