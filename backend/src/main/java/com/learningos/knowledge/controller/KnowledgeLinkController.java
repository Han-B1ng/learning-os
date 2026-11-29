package com.learningos.knowledge.controller;

import com.learningos.knowledge.dto.CreateKnowledgeLinkRequest;
import com.learningos.knowledge.service.KnowledgeLinkService;
import com.learningos.knowledge.vo.KnowledgeLinkResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Knowledge Links", description = "Intra-workspace reference links between knowledge nodes")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class KnowledgeLinkController {

    private final KnowledgeLinkService knowledgeLinkService;

    public KnowledgeLinkController(KnowledgeLinkService knowledgeLinkService) {
        this.knowledgeLinkService = knowledgeLinkService;
    }

    @Operation(summary = "Create a reference link between two active knowledge nodes in the same workspace")
    @PostMapping("/links")
    @ResponseStatus(HttpStatus.CREATED)
    public KnowledgeLinkResponse createLink(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateKnowledgeLinkRequest request
    ) {
        return knowledgeLinkService.createLink(workspaceId, request);
    }

    @Operation(summary = "List bidirectional reference links connected to a knowledge node")
    @GetMapping("/nodes/{nodeId}/links")
    public List<KnowledgeLinkResponse> listNodeLinks(
            @PathVariable UUID workspaceId,
            @PathVariable UUID nodeId
    ) {
        return knowledgeLinkService.listNodeLinks(workspaceId, nodeId);
    }

    @Operation(summary = "Delete a knowledge reference link")
    @DeleteMapping("/links/{linkId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLink(
            @PathVariable UUID workspaceId,
            @PathVariable UUID linkId
    ) {
        knowledgeLinkService.deleteLink(workspaceId, linkId);
    }
}
