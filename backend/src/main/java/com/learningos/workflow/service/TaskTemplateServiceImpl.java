package com.learningos.workflow.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeNodeAccessApi;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.entity.TaskTemplateEntity;
import com.learningos.workflow.mapper.TaskTemplateMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TaskTemplateServiceImpl implements TaskTemplateApi {

    private static final Set<String> ALLOWED_PRIORITIES = Set.of("urgent", "high", "medium", "low", "none");

    private record SeedTemplate(String name, String description, String priority, List<String> subtasks, int sort) {
    }

    private static final List<SeedTemplate> DEFAULT_TEMPLATES = List.of(
            new SeedTemplate(
                    "精读资料",
                    "## 阅读目标\n- 明确核心问题与前置假设\n\n## 关键笔记\n- ",
                    "medium",
                    List.of("通读并标记核心问题", "梳理关键概念与结构", "撰写费曼复述总结"),
                    0
            ),
            new SeedTemplate(
                    "动手实验",
                    "## 实验目标\n- 验证核心机制\n\n## 实验记录与结论\n- ",
                    "high",
                    List.of("搭建最小复现环境", "完成核心实现与边界测试", "记录踩坑与结论"),
                    1
            ),
            new SeedTemplate(
                    "概念费曼复述",
                    "## 用自己的话解释\n- \n\n## 正反例与盲区检查\n- ",
                    "medium",
                    List.of("用自己的话写出核心原理", "举出正反例并检验盲区", "建立与已有知识板块的双链"),
                    2
            )
    );

    private final TaskTemplateMapper taskTemplateMapper;
    private final KnowledgeNodeAccessApi knowledgeNodeAccessApi;
    private final ApplicationEventPublisher eventPublisher;

    public TaskTemplateServiceImpl(
            TaskTemplateMapper taskTemplateMapper,
            KnowledgeNodeAccessApi knowledgeNodeAccessApi,
            ApplicationEventPublisher eventPublisher
    ) {
        this.taskTemplateMapper = taskTemplateMapper;
        this.knowledgeNodeAccessApi = knowledgeNodeAccessApi;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public void seedDefaultTemplates(UUID workspaceId) {
        for (SeedTemplate seed : DEFAULT_TEMPLATES) {
            TaskTemplateEntity entity = new TaskTemplateEntity();
            entity.setWorkspaceId(workspaceId);
            entity.setNodeId(null);
            entity.setName(seed.name());
            entity.setDescriptionTemplate(seed.description());
            entity.setDefaultPriority(seed.priority());
            entity.setSubtaskTitles(seed.subtasks());
            entity.setSort(seed.sort());
            taskTemplateMapper.insert(entity);
        }
    }

    @Override
    public List<TaskTemplateView> listByWorkspace(UUID workspaceId) {
        return taskTemplateMapper.findByWorkspaceOrdered(workspaceId).stream()
                .map(this::toView)
                .toList();
    }

    @Override
    public List<TaskTemplateView> listEffectiveForNode(UUID workspaceId, UUID nodeId) {
        List<KnowledgeNodeAccessApi.NodeAncestor> chain = knowledgeNodeAccessApi.findAncestorChain(workspaceId, nodeId);
        Map<UUID, Integer> distanceByNodeId = new LinkedHashMap<>();
        List<UUID> ancestorIds = new java.util.ArrayList<>(chain.size());
        for (int i = 0; i < chain.size(); i++) {
            UUID id = chain.get(i).id();
            distanceByNodeId.put(id, i);
            ancestorIds.add(id);
        }

        List<TaskTemplateEntity> entities = taskTemplateMapper.findByWorkspaceAndAncestorsOrGlobal(
                workspaceId, ancestorIds);
        return entities.stream()
                .sorted(Comparator
                        .comparingInt((TaskTemplateEntity e) -> e.getNodeId() == null
                                ? Integer.MAX_VALUE
                                : distanceByNodeId.getOrDefault(e.getNodeId(), Integer.MAX_VALUE - 1))
                        .thenComparingInt(e -> e.getSort() != null ? e.getSort() : 0)
                        .thenComparing(TaskTemplateEntity::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(TaskTemplateEntity::getId))
                .map(this::toView)
                .toList();
    }

    @Override
    public TaskTemplateView requireTemplateInWorkspace(UUID workspaceId, UUID templateId) {
        TaskTemplateEntity entity = taskTemplateMapper.findByIdAndWorkspace(templateId, workspaceId);
        if (entity == null) {
            throw new ResourceNotFoundException("Task template not found");
        }
        return toView(entity);
    }

    @Override
    @Transactional
    public TaskTemplateView createTemplate(
            UUID workspaceId,
            UUID nodeId,
            String name,
            String descriptionTemplate,
            String defaultPriority,
            List<String> subtaskTitles,
            Integer sort
    ) {
        if (nodeId != null) {
            knowledgeNodeAccessApi.requireActiveNodeInWorkspace(nodeId, workspaceId);
        }
        String priority = defaultPriority == null || defaultPriority.isBlank() ? "none" : defaultPriority.trim();
        if (!ALLOWED_PRIORITIES.contains(priority)) {
            throw new IllegalArgumentException("Invalid priority value");
        }
        List<String> cleanedSubtasks = subtaskTitles == null ? List.of() : subtaskTitles.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .toList();

        TaskTemplateEntity entity = new TaskTemplateEntity();
        entity.setWorkspaceId(workspaceId);
        entity.setNodeId(nodeId);
        entity.setName(name.trim());
        entity.setDescriptionTemplate(descriptionTemplate);
        entity.setDefaultPriority(priority);
        entity.setSubtaskTitles(cleanedSubtasks);
        entity.setSort(sort != null ? sort : 0);
        taskTemplateMapper.insert(entity);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "task_template", entity.getId(), "task_template.created"));
        return toView(entity);
    }

    @Override
    @Transactional
    public void deleteTemplate(UUID workspaceId, UUID templateId) {
        int deleted = taskTemplateMapper.deleteByIdAndWorkspace(templateId, workspaceId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Task template not found");
        }
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "task_template", templateId, "task_template.deleted"));
    }

    private TaskTemplateView toView(TaskTemplateEntity entity) {
        return new TaskTemplateView(
                entity.getId(),
                entity.getWorkspaceId(),
                entity.getNodeId(),
                entity.getName(),
                entity.getDescriptionTemplate(),
                entity.getDefaultPriority(),
                entity.getSubtaskTitles() != null ? entity.getSubtaskTitles() : List.of(),
                entity.getSort() != null ? entity.getSort() : 0,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
