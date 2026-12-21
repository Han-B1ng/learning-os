package com.learningos.workspace.api;

import com.learningos.common.web.ForbiddenException;

import java.util.Locale;
import java.util.UUID;

/**
 * Public interface of the workspace module for workspace authorization and atomic task number allocation.
 */
public interface WorkspaceAccessApi {

    record AllocatedTaskNumber(String issuePrefix, long taskNumber) {
        public String identifier() {
            return issuePrefix + "-" + taskNumber;
        }
    }

    enum WorkspaceRole {
        OWNER, ADMIN, MEMBER, VIEWER;

        public static WorkspaceRole fromValue(String value) {
            return valueOf(value.toUpperCase(Locale.ROOT));
        }

        public boolean canWrite() {
            return this != VIEWER;
        }

        public boolean canAdminister() {
            return this == OWNER || this == ADMIN;
        }
    }

    WorkspaceRole requireWorkspaceRead(UUID workspaceId, UUID userId);

    default WorkspaceRole requireWorkspaceWrite(UUID workspaceId, UUID userId) {
        WorkspaceRole role = requireWorkspaceRead(workspaceId, userId);
        if (!role.canWrite()) {
            throw new ForbiddenException("Read-only viewer cannot modify this team workspace");
        }
        return role;
    }

    default WorkspaceRole requireWorkspaceAdmin(UUID workspaceId, UUID userId) {
        WorkspaceRole role = requireWorkspaceWrite(workspaceId, userId);
        if (!role.canAdminister()) {
            throw new ForbiddenException("Workspace administrator permission required");
        }
        return role;
    }

    default void requireOwnedWorkspace(UUID workspaceId, UUID userId) {
        requireWorkspaceWrite(workspaceId, userId);
    }

    /**
     * Validates the assignee while holding the scope and membership stable for the caller's transaction.
     */
    void requireWorkspaceAssignee(UUID workspaceId, UUID actorUserId, UUID assigneeUserId);

    /**
     * Atomically allocates the next monotonically increasing task number within the workspace.
     * Must be called inside the caller's active transaction.
     */
    AllocatedTaskNumber allocateNextTaskNumber(UUID workspaceId);

    /**
     * Creates a default personal learning workspace (with default workflow statuses and templates)
     * for a newly registered user within the caller's active transaction.
     */
    UUID createDefaultPersonalWorkspace(UUID ownerUserId);
}
