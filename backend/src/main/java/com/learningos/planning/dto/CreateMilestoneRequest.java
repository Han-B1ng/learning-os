package com.learningos.planning.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateMilestoneRequest(
        @NotBlank(message = "Milestone name must not be blank")
        @Size(max = 120, message = "Milestone name must be at most 120 characters")
        String name,
        String description,
        LocalDate targetDate,
        Integer sort
) {
}
