package com.learningos.planning.dto;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateReviewRecordRequest(
        UUID nodeId,
        UUID taskId,
        String outcome,
        @Size(max = 10000, message = "Review note must be at most 10000 characters")
        String note,
        LocalDate nextReviewDate
) {
}
