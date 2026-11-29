package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

@Schema(description = "Request payload for attaching an external learning resource (URL must use http:// or https://)")
public record CreateExternalResourceRequest(
        @Schema(description = "Optional knowledge node ID (at least one of nodeId or taskId is required)")
        UUID nodeId,

        @Schema(description = "Optional task ID (at least one of nodeId or taskId is required)")
        UUID taskId,

        @Schema(description = "Resource title", example = "MIT 6.824 Raft Paper")
        @NotBlank(message = "title must not be blank")
        @Size(max = 200, message = "title must not exceed 200 characters")
        String title,

        @Schema(description = "Resource URL (must start with http:// or https://)", example = "https://pdos.csail.mit.edu/6.824/papers/raft-extended.pdf")
        @NotBlank(message = "url must not be blank")
        @Size(max = 2048, message = "url must not exceed 2048 characters")
        String url,

        @Schema(description = "Resource type: link or note (defaults to link)", allowableValues = {"link", "note"})
        String resourceType,

        @Schema(description = "Optional sort order")
        Integer sort
) {
}
