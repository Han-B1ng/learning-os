package com.learningos.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

@Schema(description = "Request payload for quick-capturing a task into workspace Inbox")
public record CreateInboxTaskRequest(
        @Schema(description = "Task title", example = "Read Raft paper section 5")
        @NotBlank(message = "title must not be blank")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Schema(description = "Optional Markdown description")
        String description,

        @Schema(description = "Optional priority (defaults to none)", allowableValues = {"urgent", "high", "medium", "low", "none"})
        String priority,

        @Schema(description = "Optional snooze-until timestamp (UTC)")
        Instant snoozedUntil
) {
    public CreateInboxTaskRequest(String title, String description) {
        this(title, description, null, null);
    }
}
