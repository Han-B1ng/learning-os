package com.learningos.workspace.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.identity.RequestActorContext;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.identity.api.UserIdentityApi;
import com.learningos.workflow.api.TaskTemplateApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workspace.api.WorkspaceAccessApi;
import com.learningos.workspace.dto.CreateWorkspaceRequest;
import com.learningos.workspace.dto.UpdateWorkspaceRequest;
import com.learningos.workspace.entity.WorkspaceEntity;
import com.learningos.workspace.mapper.CollaborationRepository;
import com.learningos.workspace.mapper.WorkspaceMapper;
import com.learningos.workspace.vo.WorkspaceMemberResponse;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class WorkspaceService implements WorkspaceAccessApi {

    private static final Pattern ISSUE_PREFIX_PATTERN = Pattern.compile("^[A-Z0-9]{2,12}$");

    private final CurrentUserProvider currentUserProvider;
    private final UserIdentityApi userIdentityApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final TaskTemplateApi taskTemplateApi;
    private final ActivityLogApi activityLogApi;
    private final WorkspaceMapper workspaceMapper;
    private final CollaborationRepository repository;
    private final CollaborationService collaboration;

    public WorkspaceService(
            CurrentUserProvider currentUserProvider,
            UserIdentityApi userIdentityApi,
            WorkflowStatusApi workflowStatusApi,
            TaskTemplateApi taskTemplateApi,
            ActivityLogApi activityLogApi,
            WorkspaceMapper workspaceMapper,
            CollaborationRepository repository,
            CollaborationService collaboration
    ) {
        this.currentUserProvider = currentUserProvider;
        this.userIdentityApi = userIdentityApi;
        this.workflowStatusApi = workflowStatusApi;
        this.taskTemplateApi = taskTemplateApi;
        this.activityLogApi = activityLogApi;
        this.workspaceMapper = workspaceMapper;
        this.repository = repository;
        this.collaboration = collaboration;
    }

    @Transactional
    public WorkspaceResponse createWorkspace(CreateWorkspaceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        userIdentityApi.ensureUserExists(user);

        requireTeamDestination(request.teamId(), user.id());
        collaboration.validateGroupScope(request.groupId(), request.teamId(), user.id());
        String issuePrefix = normalizeIssuePrefix(request.issuePrefix());

        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setOwnerUserId(user.id());
        entity.setTeamId(request.teamId());
        entity.setGroupId(request.groupId());
        entity.setName(request.name().trim());
        entity.setIcon(request.icon());
        entity.setIssuePrefix(issuePrefix);
        entity.setNextTaskNumber(1L);
        entity.setVersion(0L);
        workspaceMapper.insert(entity);

        workflowStatusApi.seedDefaultStatuses(entity.getId());
        taskTemplateApi.seedDefaultTemplates(entity.getId());
        activityLogApi.recordUserRestActivity(
                entity.getId(),
                user.id(),
                "workspace.created",
                "workspace",
                entity.getId(),
                Map.of("name", entity.getName(), "issuePrefix", issuePrefix)
        );
        return requireAccessibleWorkspace(entity.getId(), user.id());
    }

    public List<WorkspaceResponse> listWorkspaces() {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        return repository.workspaces(user.id()).stream()
                .filter(ws -> actorAllows(ws.id()))
                .toList();
    }

    public List<WorkspaceMemberResponse> listWorkspaceMembers(UUID workspaceId) {
        UUID userId = currentUserProvider.requireCurrentUser().id();
        WorkspaceResponse workspace = requireAccessibleWorkspace(workspaceId, userId);
        return workspace.teamId() == null ? repository.personalMember(userId).stream().toList()
                : repository.teamMembers(workspace.teamId());
    }

    @Transactional
    public WorkspaceResponse updateWorkspace(UUID workspaceId, UpdateWorkspaceRequest request) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        WorkspaceResponse workspace = requireAccessibleWorkspace(workspaceId, user.id());
        requireWorkspaceAdmin(workspaceId, user.id());
        boolean movingToTeam = request.teamId() != null && !request.teamId().equals(workspace.teamId());
        if (movingToTeam && workspace.teamId() != null) {
            throw new IllegalArgumentException("Only personal workspaces can be moved into a team");
        }
        // Group deletion locks the team before clearing workspace references.
        requireTeamDestination(movingToTeam ? request.teamId() : workspace.teamId(), user.id());
        repository.lockWorkspace(workspaceId);
        requireWorkspaceAdmin(workspaceId, user.id());
        WorkspaceEntity existing = workspaceMapper.selectById(workspaceId);
        if (!Objects.equals(existing.getVersion(), request.version())
                || !Objects.equals(existing.getTeamId(), workspace.teamId())) {
            throw new ConflictException("Workspace version conflict; please reload and retry");
        }

        if (movingToTeam) {
            existing.setTeamId(request.teamId());
            existing.setGroupId(null);
        }
        if (Boolean.TRUE.equals(request.clearGroup()) && request.groupId() != null) {
            throw new IllegalArgumentException("Specify groupId or clearGroup");
        }
        if (request.groupId() != null) {
            collaboration.validateGroupScope(request.groupId(), existing.getTeamId(), existing.getOwnerUserId());
            existing.setGroupId(request.groupId());
        } else if (Boolean.TRUE.equals(request.clearGroup())) {
            existing.setGroupId(null);
        }

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Workspace name must not be blank");
            }
            existing.setName(trimmed);
        }
        if (request.icon() != null) {
            existing.setIcon(request.icon());
        }

        int updatedRows = workspaceMapper.updateById(existing);
        if (updatedRows == 0) {
            throw new ConflictException("Workspace version conflict; please reload and retry");
        }

        if (movingToTeam) {
            repository.clearIneligibleAssignees(workspaceId, existing.getTeamId());
        }
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "workspace.updated", "workspace", workspaceId,
                Map.of("name", existing.getName())
        );
        return requireAccessibleWorkspace(workspaceId, user.id());
    }

    private void requireTeamDestination(UUID teamId, UUID userId) {
        if (teamId != null) {
            collaboration.lockTeam(teamId);
            collaboration.requireTeamAdmin(teamId, userId);
        }
    }

    @Override
    public WorkspaceRole requireWorkspaceRead(UUID workspaceId, UUID userId) {
        return WorkspaceRole.fromValue(requireAccessibleWorkspace(workspaceId, userId).myRole());
    }

    boolean hasLiveWorkspaceMembership(UUID workspaceId, UUID userId) {
        return repository.workspace(workspaceId, userId).isPresent();
    }

    private WorkspaceResponse requireAccessibleWorkspace(UUID workspaceId, UUID userId) {
        if (!actorAllows(workspaceId)) {
            throw new ResourceNotFoundException("Workspace not found");
        }
        return repository.workspace(workspaceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found"));
    }

    private static boolean actorAllows(UUID workspaceId) {
        return RequestActorContext.get().map(actor -> actor.isWorkspaceAllowed(workspaceId)).orElse(true);
    }

    @Override
    public void requireWorkspaceAssignee(UUID workspaceId, UUID actorUserId, UUID assigneeUserId) {
        repository.lockWorkspace(workspaceId);
        WorkspaceResponse workspace = requireAccessibleWorkspace(workspaceId, actorUserId);
        if (workspace.teamId() != null) {
            repository.lockMembership(workspace.teamId(), assigneeUserId);
        }
        requireWorkspaceWrite(workspaceId, actorUserId);
        if (repository.workspace(workspaceId, assigneeUserId).isEmpty()) {
            throw new IllegalArgumentException("Assignee must be an active workspace member");
        }
    }

    @Override
    public AllocatedTaskNumber allocateNextTaskNumber(UUID workspaceId) {
        WorkspaceMapper.AllocatedTaskNumberRow row = workspaceMapper.allocateNextTaskNumber(workspaceId);
        if (row == null) {
            throw new ResourceNotFoundException("Workspace not found");
        }
        return new AllocatedTaskNumber(row.getIssuePrefix(), row.getTaskNumber());
    }

    @Override
    @Transactional
    public UUID createDefaultPersonalWorkspace(UUID ownerUserId) {
        WorkspaceEntity entity = new WorkspaceEntity();
        entity.setOwnerUserId(ownerUserId);
        entity.setName("个人学习空间");
        entity.setIcon("book");
        entity.setIssuePrefix("LOS");
        entity.setNextTaskNumber(1L);
        entity.setVersion(0L);
        workspaceMapper.insert(entity);

        workflowStatusApi.seedDefaultStatuses(entity.getId());
        taskTemplateApi.seedDefaultTemplates(entity.getId());
        activityLogApi.recordUserRestActivity(
                entity.getId(),
                ownerUserId,
                "workspace.created",
                "workspace",
                entity.getId(),
                Map.of("name", entity.getName(), "issuePrefix", "LOS")
        );
        return entity.getId();
    }

    private String normalizeIssuePrefix(String rawPrefix) {
        if (rawPrefix == null || rawPrefix.isBlank()) {
            return "LOS";
        }
        String normalized = rawPrefix.trim().toUpperCase(Locale.ROOT);
        if (!ISSUE_PREFIX_PATTERN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("issuePrefix must match ^[A-Z0-9]{2,12}$");
        }
        return normalized;
    }

}
