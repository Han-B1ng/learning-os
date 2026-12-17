package com.learningos.task.api;

import com.learningos.task.vo.TaskResponse;

import java.util.List;
import java.util.UUID;

/**
 * Public read-only interface of the task module for loading default active workspace tasks.
 */
public interface TaskQueryApi {

    List<TaskResponse> listDefaultActiveTasks(UUID workspaceId);
}
