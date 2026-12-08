package com.learningos.planning.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateCycleRequest(
        Long version,
        @Size(max = 120, message = "Cycle name must be at most 120 characters")
        String name,
        String goal,
        LocalDate startDate,
        LocalDate endDate,
        String status
) {
}
