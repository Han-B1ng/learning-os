package com.learningos.workflow.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.TaskTemplateView;
import com.learningos.workflow.dto.CreateTaskTemplateRequest;
import com.learningos.workflow.entity.TaskTemplateEntity;
import com.learningos.workflow.mapper.TaskTemplateMapper;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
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
    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;

    public TaskTemplateServiceImpl(
            TaskTemplateMapper taskTemplateMapper,
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi
    ) {
        this.taskTemplateMapper = taskTemplateMapper;
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
    }

    public List<TaskTemplateView> listTemplatesForCurrentUser(UUID workspaceId) {
        requireOwnedWorkspace(workspaceId);
        return listByWorkspace(workspaceId);
    }

    @Transactional
    public TaskTemplateView createTemplateForCurrentUser(UUID workspaceId, CreateTaskTemplateRequest request) {
        requireOwnedWorkspace(workspaceId);
        return createTemplate(
                workspaceId,
                request.name(),
                request.descriptionTemplate(),
                request.defaultPriority(),
                request.subtaskTitles(),
                request.sort()
        );
    }

    @Transactional
    public void deleteTemplateForCurrentUser(UUID workspaceId, UUID templateId) {
        requireOwnedWorkspace(workspaceId);
        deleteTemplate(workspaceId, templateId);
    }

    private void requireOwnedWorkspace(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
    }

    @Override
    @Transactional
    public void seedDefaultTemplates(UUID workspaceId) {
        for (SeedTemplate seed : DEFAULT_TEMPLATES) {
            TaskTemplateEntity entity = new TaskTemplateEntity();
            entity.setWorkspaceId(workspaceId);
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
            String name,
            String descriptionTemplate,
            String defaultPriority,
            List<String> subtaskTitles,
            Integer sort
    ) {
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
        entity.setName(name.trim());
        entity.setDescriptionTemplate(descriptionTemplate);
        entity.setDefaultPriority(priority);
        entity.setSubtaskTitles(cleanedSubtasks);
        entity.setSort(sort != null ? sort : 0);
        taskTemplateMapper.insert(entity);
        return toView(entity);
    }

    @Override
    @Transactional
    public void deleteTemplate(UUID workspaceId, UUID templateId) {
        int deleted = taskTemplateMapper.deleteByIdAndWorkspace(templateId, workspaceId);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Task template not found");
        }
    }

    private TaskTemplateView toView(TaskTemplateEntity entity) {
        return new TaskTemplateView(
                entity.getId(),
                entity.getWorkspaceId(),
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
