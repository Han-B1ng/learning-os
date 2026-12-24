package com.learningos.task.service;

import com.learningos.task.api.TaskImportApi;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.vo.TaskResponse;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class TaskImportApiImpl implements TaskImportApi {

    private final TaskService taskService;

    public TaskImportApiImpl(TaskService taskService) {
        this.taskService = taskService;
    }

    @Override
    public TaskResponse createTask(UUID workspaceId, CreateTaskRequest request) {
        return taskService.createTask(workspaceId, request);
    }

    @Override
    public boolean addLinkedNodeIfAbsent(UUID workspaceId, UUID taskId, UUID nodeId) {
        return taskService.addLinkedNodeIfAbsent(workspaceId, taskId, new LinkTaskNodeRequest(nodeId));
    }
}
