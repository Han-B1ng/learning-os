package com.learningos.workspace.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class TeamRequests {
    private TeamRequests() {}

    @Schema(name = "CreateTeamRequest")
    public record Create(@NotBlank @Size(max = 120) String name,
                         @Pattern(regexp = "^$|^[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*$") @Size(max = 64) String slug,
                         String description, @Size(max = 64) String icon) {}

    @Schema(name = "UpdateTeamRequest")
    public record Update(@Size(max = 120) String name, String description, @Size(max = 64) String icon) {}

    @Schema(name = "AddTeamMemberRequest")
    public record AddMember(@NotBlank @Email @Size(max = 320) String email,
                            @NotBlank @Pattern(regexp = "admin|member|viewer") String role) {}

    @Schema(name = "UpdateTeamMemberRequest")
    public record UpdateMember(@NotBlank @Pattern(regexp = "owner|admin|member|viewer") String role) {}
}
