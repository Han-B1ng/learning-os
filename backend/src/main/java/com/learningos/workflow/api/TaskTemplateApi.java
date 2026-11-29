package com.learningos.workflow.api;

import java.util.List;
import java.util.UUID;

/**
 * Public interface of the workflow module for learning task templates.
 */
public interface TaskTemplateApi {

    void seedDefaultTemplates(UUID workspaceId);

    List<TaskTemplateView> listByWorkspace(UUID workspaceId);

    TaskTemplateView requireTemplateInWorkspace(UUID workspaceId, UUID templateId);

    TaskTemplateView createTemplate(
            UUID workspaceId,
            String name,
            String descriptionTemplate,
            String defaultPriority,
            List<String> subtaskTitles,
            Integer sort
    );

    void deleteTemplate(UUID workspaceId, UUID templateId);
}
