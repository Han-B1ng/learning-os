package com.learningos.workspace.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@Service
public class WorkspaceEventApplicationService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkspaceEventBroadcaster workspaceEventBroadcaster;

    public WorkspaceEventApplicationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkspaceEventBroadcaster workspaceEventBroadcaster
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.workspaceEventBroadcaster = workspaceEventBroadcaster;
    }

    public SseEmitter subscribeWorkspaceEvents(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireOwnedWorkspace(workspaceId, user.id());
        UUID sessionId = currentUserProvider.getCurrentSessionId().orElse(null);
        return workspaceEventBroadcaster.subscribe(workspaceId, user.id(), sessionId);
    }
}
