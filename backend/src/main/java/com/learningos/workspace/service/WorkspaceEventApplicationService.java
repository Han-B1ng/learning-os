package com.learningos.workspace.service;

import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@Service
public class WorkspaceEventApplicationService {

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceService workspaceService;
    private final WorkspaceEventBroadcaster workspaceEventBroadcaster;

    public WorkspaceEventApplicationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceService workspaceService,
            WorkspaceEventBroadcaster workspaceEventBroadcaster
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceService = workspaceService;
        this.workspaceEventBroadcaster = workspaceEventBroadcaster;
    }

    public SseEmitter subscribeWorkspaceEvents(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceService.requireWorkspaceRead(workspaceId, user.id());
        UUID sessionId = currentUserProvider.getCurrentSessionId().orElse(null);
        return workspaceEventBroadcaster.subscribe(workspaceId, user.id(), sessionId,
                () -> workspaceService.hasLiveWorkspaceMembership(workspaceId, user.id()));
    }
}
