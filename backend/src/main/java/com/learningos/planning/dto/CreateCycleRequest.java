package com.learningos.planning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateCycleRequest(
        @NotBlank(message = "Cycle name must not be blank")
        @Size(max = 120, message = "Cycle name must be at most 120 characters")
        String name,
        String goal,
        @NotNull(message = "startDate is required")
        LocalDate startDate,
        @NotNull(message = "endDate is required")
        LocalDate endDate,
        String status
) {
}
