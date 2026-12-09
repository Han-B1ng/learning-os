package com.learningos.workflow.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

@Schema(description = "Request payload for creating a workspace or node-scoped learning task template")
public record CreateTaskTemplateRequest(
        @Schema(description = "Optional knowledge node UUID (null for workspace global template)")
        UUID nodeId,

        @Schema(description = "Template name", example = "论文精读")
        @NotBlank(message = "name must not be blank")
        @Size(max = 120, message = "name must not exceed 120 characters")
        String name,

        @Schema(description = "Markdown description template copied into newly created tasks")
        String descriptionTemplate,

        @Schema(description = "Default priority (urgent, high, medium, low, none)", example = "medium")
        String defaultPriority,

        @Schema(description = "Pre-populated single-level subtask titles")
        List<String> subtaskTitles,

        @Schema(description = "Optional sort order", example = "0")
        Integer sort
) {
}
