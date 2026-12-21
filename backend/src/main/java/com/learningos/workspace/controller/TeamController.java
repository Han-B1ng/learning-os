package com.learningos.workspace.controller;

import com.learningos.workspace.dto.TeamRequests;
import com.learningos.workspace.service.CollaborationService;
import com.learningos.workspace.vo.TeamResponse;
import com.learningos.workspace.vo.WorkspaceMemberResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/teams")
public class TeamController {
    private final CollaborationService collaboration;

    public TeamController(CollaborationService collaboration) {
        this.collaboration = collaboration;
    }

    @GetMapping
    public List<TeamResponse> listTeams() {
        return collaboration.listTeams();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TeamResponse createTeam(@Valid @RequestBody TeamRequests.Create request) {
        return collaboration.createTeam(request);
    }

    @PatchMapping("/{teamId}")
    public TeamResponse updateTeam(@PathVariable UUID teamId, @Valid @RequestBody TeamRequests.Update request) {
        return collaboration.updateTeam(teamId, request);
    }

    @GetMapping("/{teamId}/members")
    public List<WorkspaceMemberResponse> listTeamMembers(@PathVariable UUID teamId) {
        return collaboration.listMembers(teamId);
    }

    @PostMapping("/{teamId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkspaceMemberResponse addMember(@PathVariable UUID teamId, @Valid @RequestBody TeamRequests.AddMember request) {
        return collaboration.addMember(teamId, request);
    }

    @PatchMapping("/{teamId}/members/{memberUserId}")
    public WorkspaceMemberResponse updateMember(@PathVariable UUID teamId, @PathVariable UUID memberUserId,
                                                @Valid @RequestBody TeamRequests.UpdateMember request) {
        return collaboration.updateMember(teamId, memberUserId, request);
    }

    @DeleteMapping("/{teamId}/members/{memberUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable UUID teamId, @PathVariable UUID memberUserId) {
        collaboration.removeMember(teamId, memberUserId);
    }
}
