package com.learningos.workspace.vo;

import com.learningos.identity.api.AuthSessionQueryApi;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.planning.vo.LearningCycleResponse;
import com.learningos.task.vo.InboxTaskResponse;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.vo.WorkflowStatusResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Aggregated 1-RTT initial application bootstrap payload")
public record BootstrapResponse(
        AuthSessionQueryApi.SessionSnapshot session,
        List<WorkspaceResponse> workspaces,
        UUID activeWorkspaceId,
        WorkspaceBootstrapData bootstrapData
) {

    @Schema(description = "Initial data bundle for the active workspace")
    public record WorkspaceBootstrapData(
            List<KnowledgeTreeNodeResponse> tree,
            List<InboxTaskResponse> inbox,
            List<SavedViewResponse> views,
            List<WorkflowStatusResponse> statuses,
            List<TaskResponse> tasks,
            List<LearningCycleResponse> cycles
    ) {
    }
}
