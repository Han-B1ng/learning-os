package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for creating a task and its preset subtasks from a workspace template")
public record CreateTaskFromTemplateRequest(
        @Schema(description = "Template ID in the same workspace")
        @NotNull(message = "templateId is required")
        UUID templateId,

        @Schema(description = "Target knowledge node ID (required when template includes subtasks; null creates an Inbox task if no subtasks)")
        UUID nodeId,

        @Schema(description = "Optional title override (defaults to template name)")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Schema(description = "Optional workflow status ID")
        UUID statusId
) {
}
