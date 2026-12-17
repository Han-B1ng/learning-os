package com.learningos.workspace.service;

import com.learningos.identity.api.AuthSessionQueryApi;
import com.learningos.knowledge.api.KnowledgeTreeQueryApi;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.planning.api.PlanningCycleQueryApi;
import com.learningos.planning.vo.LearningCycleResponse;
import com.learningos.task.api.TaskInboxQueryApi;
import com.learningos.task.api.TaskQueryApi;
import com.learningos.task.vo.InboxTaskResponse;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import com.learningos.workspace.vo.BootstrapResponse;
import com.learningos.workspace.vo.SavedViewResponse;
import com.learningos.workspace.vo.WorkspaceResponse;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

@Service
public class BootstrapService {

    private static final int BOOTSTRAP_POOL_SIZE = 6;

    private final AuthSessionQueryApi authSessionQueryApi;
    private final WorkspaceService workspaceService;
    private final SavedViewService savedViewService;
    private final KnowledgeTreeQueryApi knowledgeTreeQueryApi;
    private final TaskInboxQueryApi taskInboxQueryApi;
    private final TaskQueryApi taskQueryApi;
    private final PlanningCycleQueryApi planningCycleQueryApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ExecutorService bootstrapExecutor;

    public BootstrapService(
            AuthSessionQueryApi authSessionQueryApi,
            WorkspaceService workspaceService,
            SavedViewService savedViewService,
            KnowledgeTreeQueryApi knowledgeTreeQueryApi,
            TaskInboxQueryApi taskInboxQueryApi,
            TaskQueryApi taskQueryApi,
            PlanningCycleQueryApi planningCycleQueryApi,
            WorkflowStatusApi workflowStatusApi
    ) {
        this.authSessionQueryApi = authSessionQueryApi;
        this.workspaceService = workspaceService;
        this.savedViewService = savedViewService;
        this.knowledgeTreeQueryApi = knowledgeTreeQueryApi;
        this.taskInboxQueryApi = taskInboxQueryApi;
        this.taskQueryApi = taskQueryApi;
        this.planningCycleQueryApi = planningCycleQueryApi;
        this.workflowStatusApi = workflowStatusApi;
        AtomicInteger threadSeq = new AtomicInteger(1);
        this.bootstrapExecutor = Executors.newFixedThreadPool(BOOTSTRAP_POOL_SIZE, runnable -> {
            Thread thread = new Thread(runnable, "bootstrap-query-" + threadSeq.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    public void shutdownExecutor() {
        bootstrapExecutor.shutdown();
    }

    public BootstrapResponse loadBootstrap(UUID requestedWorkspaceId) {
        AuthSessionQueryApi.SessionSnapshot session = authSessionQueryApi.getCurrentSessionSnapshot();
        if (!session.authenticated() || session.user() == null) {
            return new BootstrapResponse(session, List.of(), null, null);
        }

        List<WorkspaceResponse> workspaces = workspaceService.listWorkspaces();
        if (workspaces.isEmpty()) {
            return new BootstrapResponse(session, List.of(), null, null);
        }

        UUID activeWorkspaceId = resolveActiveWorkspaceId(workspaces, requestedWorkspaceId);
        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();

        CompletableFuture<List<KnowledgeTreeNodeResponse>> treeFuture = supplyWithRequestContext(
                requestAttributes,
                () -> knowledgeTreeQueryApi.getTree(activeWorkspaceId, false)
        );
        CompletableFuture<List<InboxTaskResponse>> inboxFuture = supplyWithRequestContext(
                requestAttributes,
                () -> taskInboxQueryApi.listDefaultInbox(activeWorkspaceId)
        );
        CompletableFuture<List<SavedViewResponse>> viewsFuture = supplyWithRequestContext(
                requestAttributes,
                () -> savedViewService.listViews(activeWorkspaceId)
        );
        CompletableFuture<List<WorkflowStatusResponse>> statusesFuture = supplyWithRequestContext(
                requestAttributes,
                () -> workflowStatusApi.listByWorkspaceId(activeWorkspaceId, true)
                        .stream()
                        .map(view -> new WorkflowStatusResponse(
                                view.id(),
                                view.scopeNodeId(),
                                view.name(),
                                view.color(),
                                view.category(),
                                view.sort(),
                                view.isDefault()
                        ))
                        .toList()
        );
        CompletableFuture<List<TaskResponse>> tasksFuture = supplyWithRequestContext(
                requestAttributes,
                () -> taskQueryApi.listDefaultActiveTasks(activeWorkspaceId)
        );
        CompletableFuture<List<LearningCycleResponse>> cyclesFuture = supplyWithRequestContext(
                requestAttributes,
                () -> planningCycleQueryApi.listCycles(activeWorkspaceId)
        );

        try {
            CompletableFuture.allOf(
                    treeFuture,
                    inboxFuture,
                    viewsFuture,
                    statusesFuture,
                    tasksFuture,
                    cyclesFuture
            ).join();
        } catch (CompletionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw ex;
        }

        return new BootstrapResponse(
                session,
                workspaces,
                activeWorkspaceId,
                new BootstrapResponse.WorkspaceBootstrapData(
                        treeFuture.join(),
                        inboxFuture.join(),
                        viewsFuture.join(),
                        statusesFuture.join(),
                        tasksFuture.join(),
                        cyclesFuture.join()
                )
        );
    }

    private <T> CompletableFuture<T> supplyWithRequestContext(
            RequestAttributes requestAttributes,
            Supplier<T> supplier
    ) {
        return CompletableFuture.supplyAsync(() -> {
            RequestAttributes previous = RequestContextHolder.getRequestAttributes();
            try {
                if (requestAttributes != null) {
                    RequestContextHolder.setRequestAttributes(requestAttributes);
                } else {
                    RequestContextHolder.resetRequestAttributes();
                }
                return supplier.get();
            } finally {
                if (previous != null) {
                    RequestContextHolder.setRequestAttributes(previous);
                } else {
                    RequestContextHolder.resetRequestAttributes();
                }
            }
        }, bootstrapExecutor);
    }

    private static UUID resolveActiveWorkspaceId(List<WorkspaceResponse> workspaces, UUID requestedWorkspaceId) {
        if (requestedWorkspaceId != null) {
            for (WorkspaceResponse workspace : workspaces) {
                if (requestedWorkspaceId.equals(workspace.id())) {
                    return requestedWorkspaceId;
                }
            }
        }
        return workspaces.get(0).id();
    }
}
