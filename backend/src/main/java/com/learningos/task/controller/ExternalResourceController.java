package com.learningos.task.controller;

import com.learningos.task.dto.CreateExternalResourceRequest;
import com.learningos.task.service.ExternalResourceService;
import com.learningos.task.vo.ExternalResourceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "External Resources", description = "External learning links and notes attached to knowledge nodes or tasks")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/resources")
public class ExternalResourceController {

    private final ExternalResourceService externalResourceService;

    public ExternalResourceController(ExternalResourceService externalResourceService) {
        this.externalResourceService = externalResourceService;
    }

    @Operation(summary = "Attach an external learning resource (http/https URL only)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExternalResourceResponse createResource(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateExternalResourceRequest request
    ) {
        return externalResourceService.createResource(workspaceId, request);
    }

    @Operation(summary = "List external learning resources in a workspace, optionally filtered by nodeId or taskId")
    @GetMapping
    public List<ExternalResourceResponse> listResources(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Optional knowledge node ID filter")
            @RequestParam(required = false) UUID nodeId,
            @Parameter(description = "Optional task ID filter")
            @RequestParam(required = false) UUID taskId
    ) {
        return externalResourceService.listResources(workspaceId, nodeId, taskId);
    }

    @Operation(summary = "Delete an external learning resource")
    @DeleteMapping("/{resourceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteResource(@PathVariable UUID workspaceId, @PathVariable UUID resourceId) {
        externalResourceService.deleteResource(workspaceId, resourceId);
    }
}
