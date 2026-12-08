package com.learningos.workspace.controller;

import com.learningos.workspace.service.WorkspaceEventApplicationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@Tag(name = "Workspace Events", description = "Real-time workspace change notifications via Server-Sent Events")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class WorkspaceEventController {

    private final WorkspaceEventApplicationService workspaceEventApplicationService;

    public WorkspaceEventController(WorkspaceEventApplicationService workspaceEventApplicationService) {
        this.workspaceEventApplicationService = workspaceEventApplicationService;
    }

    @Operation(summary = "Subscribe to real-time workspace change events (SSE)")
    @ApiResponse(
            responseCode = "200",
            description = "SSE stream emitting connected, workspace_changed, and heartbeat events",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE, schema = @Schema(type = "string"))
    )
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(@PathVariable UUID workspaceId) {
        return workspaceEventApplicationService.subscribeWorkspaceEvents(workspaceId);
    }
}
