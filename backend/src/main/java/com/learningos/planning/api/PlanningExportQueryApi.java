package com.learningos.planning.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Bulk read of an authorized workspace's planning and review records. */
public interface PlanningExportQueryApi {
    Snapshot loadPlanning(UUID workspaceId);

    record Snapshot(List<Cycle> cycles, List<Milestone> milestones, List<Review> reviews) {}

    record Cycle(String name, String status, LocalDate startDate, LocalDate endDate) {}

    record Milestone(String name, LocalDate targetDate, boolean completed) {}

    record Review(UUID targetId, String outcome, String note, Instant reviewedAt) {}
}
