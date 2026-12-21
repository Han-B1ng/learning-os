package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Workspace representation")
public record WorkspaceResponse(
        UUID id,
        String name,
        String icon,
        String issuePrefix,
        Long version,
        Instant createdAt,
        Instant updatedAt, UUID teamId, String teamName, UUID groupId, String groupName, String myRole
) {
}
