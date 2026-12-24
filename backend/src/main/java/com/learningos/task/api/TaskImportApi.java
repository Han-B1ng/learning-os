package com.learningos.task.api;

import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.vo.TaskResponse;

import java.util.UUID;

/**
 * Public interface of the task module for workspace Markdown / Obsidian vault import.
 */
public interface TaskImportApi {

    TaskResponse createTask(UUID workspaceId, CreateTaskRequest request);

    boolean addLinkedNodeIfAbsent(UUID workspaceId, UUID taskId, UUID nodeId);
}
