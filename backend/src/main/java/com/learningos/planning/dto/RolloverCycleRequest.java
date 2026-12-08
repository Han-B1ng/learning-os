package com.learningos.planning.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record RolloverCycleRequest(
        @NotNull(message = "targetCycleId is required")
        UUID targetCycleId,
        Boolean markSourceCompleted
) {
}
