package com.learningos.planning.controller;

import com.learningos.planning.dto.AttachTasksRequest;
import com.learningos.planning.dto.CreateCycleRequest;
import com.learningos.planning.dto.CreateMilestoneRequest;
import com.learningos.planning.dto.CreateReviewRecordRequest;
import com.learningos.planning.dto.RolloverCycleRequest;
import com.learningos.planning.dto.UpdateCycleRequest;
import com.learningos.planning.dto.UpdateMilestoneRequest;
import com.learningos.planning.service.CycleService;
import com.learningos.planning.service.MilestoneService;
import com.learningos.planning.service.ReviewRecordService;
import com.learningos.planning.vo.CycleRolloverResponse;
import com.learningos.planning.vo.LearningCycleResponse;
import com.learningos.planning.vo.LearningMilestoneResponse;
import com.learningos.planning.vo.PlanningReviewSummaryResponse;
import com.learningos.planning.vo.ReviewRecordResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class PlanningController {

    private final CycleService cycleService;
    private final MilestoneService milestoneService;
    private final ReviewRecordService reviewRecordService;

    public PlanningController(
            CycleService cycleService,
            MilestoneService milestoneService,
            ReviewRecordService reviewRecordService
    ) {
        this.cycleService = cycleService;
        this.milestoneService = milestoneService;
        this.reviewRecordService = reviewRecordService;
    }

    // ---- Cycles ----

    @GetMapping("/cycles")
    public List<LearningCycleResponse> listCycles(@PathVariable UUID workspaceId) {
        return cycleService.listCycles(workspaceId);
    }

    @PostMapping("/cycles")
    @ResponseStatus(HttpStatus.CREATED)
    public LearningCycleResponse createCycle(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateCycleRequest request
    ) {
        return cycleService.createCycle(workspaceId, request);
    }

    @PatchMapping("/cycles/{cycleId}")
    public LearningCycleResponse updateCycle(
            @PathVariable UUID workspaceId,
            @PathVariable UUID cycleId,
            @Valid @RequestBody UpdateCycleRequest request
    ) {
        return cycleService.updateCycle(workspaceId, cycleId, request);
    }

    @DeleteMapping("/cycles/{cycleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCycle(
            @PathVariable UUID workspaceId,
            @PathVariable UUID cycleId
    ) {
        cycleService.deleteCycle(workspaceId, cycleId);
    }

    @PostMapping("/cycles/{cycleId}/tasks")
    public LearningCycleResponse attachCycleTasks(
            @PathVariable UUID workspaceId,
            @PathVariable UUID cycleId,
            @Valid @RequestBody AttachTasksRequest request
    ) {
        return cycleService.attachTasks(workspaceId, cycleId, request);
    }

    @DeleteMapping("/cycles/{cycleId}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void detachCycleTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID cycleId,
            @PathVariable UUID taskId
    ) {
        cycleService.detachTask(workspaceId, cycleId, taskId);
    }

    @PostMapping("/cycles/{cycleId}/rollover")
    public CycleRolloverResponse rolloverCycle(
            @PathVariable UUID workspaceId,
            @PathVariable UUID cycleId,
            @Valid @RequestBody RolloverCycleRequest request
    ) {
        return cycleService.rolloverCycle(workspaceId, cycleId, request);
    }

    // ---- Milestones ----

    @GetMapping("/milestones")
    public List<LearningMilestoneResponse> listMilestones(@PathVariable UUID workspaceId) {
        return milestoneService.listMilestones(workspaceId);
    }

    @PostMapping("/milestones")
    @ResponseStatus(HttpStatus.CREATED)
    public LearningMilestoneResponse createMilestone(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateMilestoneRequest request
    ) {
        return milestoneService.createMilestone(workspaceId, request);
    }

    @PatchMapping("/milestones/{milestoneId}")
    public LearningMilestoneResponse updateMilestone(
            @PathVariable UUID workspaceId,
            @PathVariable UUID milestoneId,
            @Valid @RequestBody UpdateMilestoneRequest request
    ) {
        return milestoneService.updateMilestone(workspaceId, milestoneId, request);
    }

    @DeleteMapping("/milestones/{milestoneId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMilestone(
            @PathVariable UUID workspaceId,
            @PathVariable UUID milestoneId
    ) {
        milestoneService.deleteMilestone(workspaceId, milestoneId);
    }

    @PostMapping("/milestones/{milestoneId}/tasks")
    public LearningMilestoneResponse attachMilestoneTasks(
            @PathVariable UUID workspaceId,
            @PathVariable UUID milestoneId,
            @Valid @RequestBody AttachTasksRequest request
    ) {
        return milestoneService.attachTasks(workspaceId, milestoneId, request);
    }

    @DeleteMapping("/milestones/{milestoneId}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void detachMilestoneTask(
            @PathVariable UUID workspaceId,
            @PathVariable UUID milestoneId,
            @PathVariable UUID taskId
    ) {
        milestoneService.detachTask(workspaceId, milestoneId, taskId);
    }

    // ---- Reviews ----

    @GetMapping("/planning/review-summary")
    public PlanningReviewSummaryResponse getReviewSummary(@PathVariable UUID workspaceId) {
        return reviewRecordService.getReviewSummary(workspaceId);
    }

    @GetMapping("/reviews")
    public List<ReviewRecordResponse> listReviews(
            @PathVariable UUID workspaceId,
            @RequestParam(required = false) UUID nodeId,
            @RequestParam(required = false) UUID taskId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueBefore,
            @RequestParam(required = false) Integer limit
    ) {
        return reviewRecordService.listReviews(workspaceId, nodeId, taskId, dueBefore, limit);
    }

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewRecordResponse createReview(
            @PathVariable UUID workspaceId,
            @Valid @RequestBody CreateReviewRecordRequest request
    ) {
        return reviewRecordService.createReview(workspaceId, request);
    }

    @DeleteMapping("/reviews/{reviewId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReview(
            @PathVariable UUID workspaceId,
            @PathVariable UUID reviewId
    ) {
        reviewRecordService.deleteReview(workspaceId, reviewId);
    }
}
