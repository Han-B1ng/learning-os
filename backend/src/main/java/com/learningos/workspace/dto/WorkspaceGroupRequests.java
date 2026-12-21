package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class WorkspaceGroupRequests {
    private WorkspaceGroupRequests() {}

    @Schema(name = "CreateWorkspaceGroupRequest")
    public record Create(@NotBlank @Size(max = 100) String name, UUID teamId, Integer sort) {}

    @Schema(name = "UpdateWorkspaceGroupRequest")
    public record Update(@Size(max = 100) String name, Integer sort) {}
}
