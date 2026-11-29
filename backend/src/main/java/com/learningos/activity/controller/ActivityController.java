package com.learningos.activity.controller;

import com.learningos.activity.service.ActivityService;
import com.learningos.activity.vo.ActivityPageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Activity", description = "Workspace activity history")
@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/activities")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @Operation(summary = "List workspace activity logs ordered by createdAt DESC, id DESC with cursor pagination")
    @GetMapping
    public ActivityPageResponse listActivities(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Page size (1..100, default 20)")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "Opaque cursor returned by previous page")
            @RequestParam(required = false) String cursor
    ) {
        return activityService.listActivities(workspaceId, limit, cursor);
    }
}
