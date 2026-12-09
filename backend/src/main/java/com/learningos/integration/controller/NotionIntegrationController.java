package com.learningos.integration.controller;

import com.learningos.integration.dto.ArchiveTaskToNotionRequest;
import com.learningos.integration.dto.NotionSearchRequest;
import com.learningos.integration.dto.UpsertNotionIntegrationRequest;
import com.learningos.integration.service.NotionIntegrationService;
import com.learningos.integration.vo.NotionArchiveResultResponse;
import com.learningos.integration.vo.NotionIntegrationStatusResponse;
import com.learningos.integration.vo.NotionPagePreviewResponse;
import com.learningos.integration.vo.NotionPageSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Integrations", description = "One-way on-demand Notion read and task archiving adapter")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class NotionIntegrationController {

    private final NotionIntegrationService notionIntegrationService;

    public NotionIntegrationController(NotionIntegrationService notionIntegrationService) {
        this.notionIntegrationService = notionIntegrationService;
    }

    @Operation(summary = "Get Notion integration connection status for a workspace")
    @GetMapping("/integrations/notion")
    public NotionIntegrationStatusResponse getNotionStatus(@PathVariable UUID workspaceId) {
        return notionIntegrationService.getStatus(workspaceId);
    }

    @Operation(summary = "Connect or update the workspace Notion integration token (encrypted at rest)")
    @PutMapping("/integrations/notion")
    public NotionIntegrationStatusResponse upsertNotionIntegration(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody UpsertNotionIntegrationRequest request
    ) {
        return notionIntegrationService.upsertNotionIntegration(workspaceId, request);
    }

    @Operation(summary = "Disconnect and remove stored Notion integration credentials")
    @DeleteMapping("/integrations/notion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnectNotion(@PathVariable UUID workspaceId) {
        notionIntegrationService.disconnectNotion(workspaceId);
    }

    @Operation(summary = "Search accessible Notion pages on demand")
    @PostMapping("/integrations/notion/search")
    public List<NotionPageSummaryResponse> searchNotionPages(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody(required = false) NotionSearchRequest request
    ) {
        return notionIntegrationService.searchPages(workspaceId, request);
    }

    @Operation(summary = "Fetch an on-demand Markdown outline preview of a linked Notion resource")
    @GetMapping("/resources/{resourceId}/notion-preview")
    public NotionPagePreviewResponse previewNotionResource(
            @PathVariable UUID workspaceId,
            @PathVariable UUID resourceId
    ) {
        return notionIntegrationService.previewResource(workspaceId, resourceId);
    }

    @Operation(summary = "Archive a task summary, comments, and learning reviews to a Notion page")
    @PostMapping("/tasks/{taskId}/archive-to-notion")
    @ResponseStatus(HttpStatus.CREATED)
    public NotionArchiveResultResponse archiveTaskToNotion(
            @PathVariable UUID workspaceId,
            @PathVariable UUID taskId,
            @Valid @RequestBody(required = false) ArchiveTaskToNotionRequest request
    ) {
        return notionIntegrationService.archiveTaskToNotion(workspaceId, taskId, request);
    }
}
