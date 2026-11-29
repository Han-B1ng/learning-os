package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Secondary knowledge node linked to a task (does not affect primary ownership or graph stats)")
public record TaskLinkedNodeResponse(
        UUID nodeId,
        String nodeName,
        Instant createdAt
) {
}
