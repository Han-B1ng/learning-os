package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Aggregated Trash contents (trashed knowledge nodes and trashed tasks) for a workspace")
public record WorkspaceTrashResponse(
        UUID workspaceId,
        List<TrashedNodeItem> trashedNodes,
        List<TrashedTaskItem> trashedTasks
) {
}
