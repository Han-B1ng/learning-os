package com.learningos.task.controller;

import com.learningos.task.dto.CreateInboxTaskRequest;
import com.learningos.task.service.InboxService;
import com.learningos.task.vo.InboxTaskResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

@Tag(name = "Inbox", description = "Workspace-level quick capture for unassigned tasks")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/inbox")
public class InboxController {

    private final InboxService inboxService;

    public InboxController(InboxService inboxService) {
        this.inboxService = inboxService;
    }

    @Operation(summary = "Quick-capture a task into the workspace Inbox (nodeId = null, default backlog status)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InboxTaskResponse captureToInbox(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateInboxTaskRequest request
    ) {
        return inboxService.captureToInbox(workspaceId, request);
    }

    @Operation(summary = "List active Inbox tasks in the workspace (hides future snoozed tasks by default)")
    @GetMapping
    public List<InboxTaskResponse> listInbox(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Include tasks snoozed into the future (default false)")
            @RequestParam(defaultValue = "false") boolean includeSnoozed,
            @Parameter(description = "Optional priority filter (urgent, high, medium, low, none)")
            @RequestParam(required = false) String priority
    ) {
        return inboxService.listInbox(workspaceId, includeSnoozed, priority);
    }
}
