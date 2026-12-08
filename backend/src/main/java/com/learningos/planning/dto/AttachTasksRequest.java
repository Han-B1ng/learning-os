package com.learningos.planning.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record AttachTasksRequest(
        @NotEmpty(message = "taskIds must not be empty")
        List<@NotNull UUID> taskIds
) {
}
