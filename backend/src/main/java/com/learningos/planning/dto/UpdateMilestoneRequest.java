package com.learningos.planning.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateMilestoneRequest(
        Long version,
        @Size(max = 120, message = "Milestone name must be at most 120 characters")
        String name,
        String description,
        LocalDate targetDate,
        Boolean clearTargetDate,
        Integer sort,
        Boolean completed
) {
}
