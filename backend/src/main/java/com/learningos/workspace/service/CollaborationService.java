package com.learningos.workspace.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.id.UuidV7IdentifierGenerator;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ForbiddenException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.workspace.api.WorkspaceAccessApi.WorkspaceRole;
import com.learningos.workspace.dto.TeamRequests;
import com.learningos.workspace.dto.WorkspaceGroupRequests;
import com.learningos.workspace.mapper.CollaborationRepository;
import com.learningos.workspace.vo.TeamResponse;
import com.learningos.workspace.vo.WorkspaceGroupResponse;
import com.learningos.workspace.vo.WorkspaceMemberResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class CollaborationService {
    private final CurrentUserProvider users;
    private final CollaborationRepository repository;
    private final ApplicationEventPublisher events;
    private final UuidV7IdentifierGenerator ids;

    public CollaborationService(CurrentUserProvider users, CollaborationRepository repository,
                                ApplicationEventPublisher events, UuidV7IdentifierGenerator ids) {
        this.users = users;
        this.repository = repository;
        this.events = events;
        this.ids = ids;
    }

    public List<TeamResponse> listTeams() {
        return repository.teams(userId());
    }

    @Transactional
    public TeamResponse createTeam(TeamRequests.Create request) {
        UUID id = ids.generateUuid();
        UUID user = userId();
        String name = request.name().trim();
        String slug = request.slug() == null ? null : request.slug().trim();
        if (slug == null || slug.isEmpty()) {
            String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                    .replaceAll("^-|-$", "");
            if (base.isEmpty()) {
                base = "team";
            }
            slug = base.substring(0, Math.min(50, base.length())).replaceAll("-$", "")
                    + "-" + id.toString().substring(0, 8);
        }
        repository.insertTeam(id, name, slug.toLowerCase(Locale.ROOT), request.description(), request.icon(), user);
        repository.insertMember(id, user, "owner");
        return repository.team(id, user);
    }

    @Transactional
    public TeamResponse updateTeam(UUID team, TeamRequests.Update request) {
        UUID user = userId();
        lockTeam(team);
        requireTeamAdmin(team, user);
        repository.updateTeam(team, optionalName(request.name()), request.description(), request.icon());
        return repository.team(team, user);
    }

    public List<WorkspaceMemberResponse> listMembers(UUID team) {
        requireTeamRole(team, userId());
        return repository.teamMembers(team);
    }

    @Transactional
    public WorkspaceMemberResponse addMember(UUID team, TeamRequests.AddMember request) {
        lockTeam(team);
        requireTeamAdmin(team, userId());
        UUID member = repository.activeUserByEmail(request.email().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Active user not found"));
        if (!repository.insertMember(team, member, request.role())) {
            throw new ConflictException("User is already a team member");
        }
        notifyMembershipChange(team);
        return requireTeamMember(team, member);
    }

    @Transactional
    public WorkspaceMemberResponse updateMember(UUID team, UUID member, TeamRequests.UpdateMember request) {
        lockTeam(team);
        WorkspaceRole actor = requireTeamAdmin(team, userId());
        WorkspaceMemberResponse target = requireTeamMember(team, member);
        if ("owner".equals(request.role()) && actor != WorkspaceRole.OWNER) {
            throw new ForbiddenException("Only an owner may assign the owner role");
        }
        if (!"owner".equals(request.role())) {
            protectOwner(team, actor, target);
        }
        repository.updateMember(team, member, request.role());
        notifyMembershipChange(team);
        return requireTeamMember(team, member);
    }

    @Transactional
    public void removeMember(UUID team, UUID member) {
        UUID user = userId();
        lockTeam(team);
        WorkspaceRole actor = member.equals(user) ? requireTeamRole(team, user) : requireTeamAdmin(team, user);
        protectOwner(team, actor, requireTeamMember(team, member));
        repository.removeMember(team, member);
        notifyMembershipChange(team);
    }

    private void notifyMembershipChange(UUID team) {
        for (UUID workspace : repository.activeTeamWorkspaceIds(team)) {
            events.publishEvent(WorkspaceChangedEvent.fromCurrentActor(workspace, "workspace_membership", team, "updated"));
        }
    }

    private void protectOwner(UUID team, WorkspaceRole actor, WorkspaceMemberResponse target) {
        if ("owner".equals(target.role())) {
            if (actor != WorkspaceRole.OWNER) {
                throw new ForbiddenException("Only an owner may manage another owner");
            }
            if (repository.activeOwners(team) <= 1) {
                throw new ConflictException("The team must retain at least one active owner");
            }
        }
    }

    private WorkspaceMemberResponse requireTeamMember(UUID team, UUID member) {
        return repository.teamMember(team, member)
                .orElseThrow(() -> new ResourceNotFoundException("Team member not found"));
    }

    void lockTeam(UUID team) {
        if (!repository.lockTeam(team)) {
            throw new ResourceNotFoundException("Team not found");
        }
    }

    WorkspaceRole requireTeamAdmin(UUID team, UUID user) {
        WorkspaceRole role = requireTeamRole(team, user);
        if (!role.canAdminister()) {
            throw new ForbiddenException("Team administrator permission required");
        }
        return role;
    }

    private WorkspaceRole requireTeamRole(UUID team, UUID user) {
        return repository.teamRole(team, user).map(WorkspaceRole::fromValue)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
    }

    public List<WorkspaceGroupResponse> listGroups() {
        return repository.groups(userId());
    }

    @Transactional
    public WorkspaceGroupResponse createGroup(WorkspaceGroupRequests.Create request) {
        UUID id = ids.generateUuid();
        UUID user = userId();
        UUID team = request.teamId();
        if (team != null) {
            lockTeam(team);
            requireTeamAdmin(team, user);
        }
        repository.insertGroup(id, team == null ? user : null, team, request.name().trim(),
                Objects.requireNonNullElse(request.sort(), 0));
        return requireGroup(id);
    }

    @Transactional
    public WorkspaceGroupResponse updateGroup(UUID groupId, WorkspaceGroupRequests.Update request) {
        requireGroupAdmin(groupId);
        repository.updateGroup(groupId, optionalName(request.name()), request.sort());
        return requireGroup(groupId);
    }

    @Transactional
    public void removeGroup(UUID groupId) {
        requireGroupAdmin(groupId);
        repository.removeGroup(groupId);
    }

    private void requireGroupAdmin(UUID groupId) {
        WorkspaceGroupResponse group = requireGroup(groupId);
        UUID user = userId();
        if (group.teamId() != null) {
            lockTeam(group.teamId());
            requireTeamAdmin(group.teamId(), user);
        } else if (!user.equals(group.ownerUserId())) {
            throw new ResourceNotFoundException("Workspace group not found");
        }
    }

    void validateGroupScope(UUID groupId, UUID team, UUID owner) {
        if (groupId == null) {
            return;
        }
        WorkspaceGroupResponse group = requireGroup(groupId);
        if (!Objects.equals(team, group.teamId()) || (team == null && !owner.equals(group.ownerUserId()))) {
            throw new ResourceNotFoundException("Workspace group not found in this scope");
        }
    }

    private WorkspaceGroupResponse requireGroup(UUID id) {
        return repository.group(id).orElseThrow(() -> new ResourceNotFoundException("Workspace group not found"));
    }

    private UUID userId() {
        return users.requireCurrentUser().id();
    }

    private static String optionalName(String name) {
        if (name == null) {
            return null;
        }
        if (name.isBlank()) {
            throw new IllegalArgumentException("Name must not be blank");
        }
        return name.trim();
    }
}
