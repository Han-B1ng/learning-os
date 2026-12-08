package com.learningos.knowledge.controller;

import com.learningos.activity.dto.CreateCommentRequest;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.dto.NodeVersionRequest;
import com.learningos.knowledge.dto.RestoreKnowledgeNodeRequest;
import com.learningos.knowledge.dto.UpdateKnowledgeNodeRequest;
import com.learningos.knowledge.service.KnowledgeBacklinkService;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import com.learningos.knowledge.vo.KnowledgeTreeNodeResponse;
import com.learningos.knowledge.vo.NodeBacklinksResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Knowledge Tree", description = "Knowledge node hierarchy and safe subtree move")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class KnowledgeNodeController {

    private final KnowledgeNodeService knowledgeNodeService;
    private final KnowledgeBacklinkService knowledgeBacklinkService;

    public KnowledgeNodeController(
            KnowledgeNodeService knowledgeNodeService,
            KnowledgeBacklinkService knowledgeBacklinkService
    ) {
        this.knowledgeNodeService = knowledgeNodeService;
        this.knowledgeBacklinkService = knowledgeBacklinkService;
    }

    @Operation(summary = "Record a Markdown learning progress comment on an active knowledge node")
    @PostMapping("/nodes/{nodeId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public ActivityLogResponse addKnowledgeNodeComment(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody CreateCommentRequest request
    ) {
        return knowledgeNodeService.addComment(workspaceId, nodeId, request.body());
    }

    @Operation(summary = "Create a knowledge node (top-level when parentId is null)")
    @PostMapping("/nodes")
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeNodeResponse createNode(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateKnowledgeNodeRequest request
    ) {
        return knowledgeNodeService.createNode(workspaceId, request);
    }

    @Operation(summary = "Fetch the knowledge tree for a workspace (excludes archived nodes by default)")
    @GetMapping("/tree")
    public List<KnowledgeTreeNodeResponse> getTree(
            @PathVariable UUID workspaceId,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return knowledgeNodeService.getTree(workspaceId, includeArchived);
    }

    @Operation(summary = "Update a knowledge node's name, description, icon, or sibling sort with optimistic locking")
    @PatchMapping("/nodes/{nodeId}")
    public KnowledgeNodeResponse updateNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody UpdateKnowledgeNodeRequest request
    ) {
        return knowledgeNodeService.updateNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Move a knowledge node subtree safely with advisory lock, cycle detection, and optimistic locking")
    @PostMapping("/nodes/{nodeId}/move")
    public KnowledgeNodeResponse moveNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody MoveKnowledgeNodeRequest request
    ) {
        return knowledgeNodeService.moveNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Archive a knowledge node and its non-deleted unarchived descendants")
    @PostMapping("/nodes/{nodeId}/archive")
    public KnowledgeNodeResponse archiveNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody NodeVersionRequest request
    ) {
        return knowledgeNodeService.archiveNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Unarchive a knowledge node and its archived descendants")
    @PostMapping("/nodes/{nodeId}/unarchive")
    public KnowledgeNodeResponse unarchiveNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody NodeVersionRequest request
    ) {
        return knowledgeNodeService.unarchiveNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Move a knowledge node subtree and all of its assigned tasks to Trash")
    @PostMapping("/nodes/{nodeId}/trash")
    public KnowledgeNodeResponse trashNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody NodeVersionRequest request
    ) {
        return knowledgeNodeService.trashNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Restore a trashed knowledge node subtree and its trashed tasks")
    @PostMapping("/nodes/{nodeId}/restore")
    public KnowledgeNodeResponse restoreNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId,
            @Valid @RequestBody RestoreKnowledgeNodeRequest request
    ) {
        return knowledgeNodeService.restoreNode(workspaceId, nodeId, request);
    }

    @Operation(summary = "Permanently delete a trashed knowledge node subtree together with its tasks and links")
    @DeleteMapping("/nodes/{nodeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permanentlyDeleteNode(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId
    ) {
        knowledgeNodeService.permanentlyDeleteNode(workspaceId, nodeId);
    }

    @Operation(summary = "Aggregate explicit links and [[NodeName]] mentions referencing this knowledge node")
    @GetMapping("/nodes/{nodeId}/backlinks")
    public NodeBacklinksResponse getBacklinks(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId
    ) {
        return knowledgeBacklinkService.getBacklinks(workspaceId, nodeId);
    }
}
