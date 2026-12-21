package com.learningos.integration.service;

import com.learningos.activity.api.ActivityLogApi;
import com.learningos.activity.vo.ActivityLogResponse;
import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ConflictException;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.integration.dto.ArchiveTaskToNotionRequest;
import com.learningos.integration.dto.NotionSearchRequest;
import com.learningos.integration.dto.UpsertNotionIntegrationRequest;
import com.learningos.integration.entity.WorkspaceIntegrationEntity;
import com.learningos.integration.mapper.WorkspaceIntegrationMapper;
import com.learningos.integration.vo.NotionArchiveResultResponse;
import com.learningos.integration.vo.NotionIntegrationStatusResponse;
import com.learningos.integration.vo.NotionPagePreviewResponse;
import com.learningos.integration.vo.NotionPageSummaryResponse;
import com.learningos.planning.api.PlanningReviewAccessApi;
import com.learningos.task.api.TaskIntegrationAccessApi;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotionIntegrationService {

    private static final String PROVIDER_NOTION = "notion";
    private static final String AUTH_MODE_INTERNAL_TOKEN = "internal_token";

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceAccessApi workspaceAccessApi;
    private final WorkspaceIntegrationMapper integrationMapper;
    private final IntegrationCryptoService cryptoService;
    private final NotionApiClient notionApiClient;
    private final TaskIntegrationAccessApi taskIntegrationAccessApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ActivityLogApi activityLogApi;
    private final PlanningReviewAccessApi planningReviewAccessApi;
    private final ApplicationEventPublisher eventPublisher;

    public NotionIntegrationService(
            CurrentUserProvider currentUserProvider,
            WorkspaceAccessApi workspaceAccessApi,
            WorkspaceIntegrationMapper integrationMapper,
            IntegrationCryptoService cryptoService,
            NotionApiClient notionApiClient,
            TaskIntegrationAccessApi taskIntegrationAccessApi,
            WorkflowStatusApi workflowStatusApi,
            ActivityLogApi activityLogApi,
            PlanningReviewAccessApi planningReviewAccessApi,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceAccessApi = workspaceAccessApi;
        this.integrationMapper = integrationMapper;
        this.cryptoService = cryptoService;
        this.notionApiClient = notionApiClient;
        this.taskIntegrationAccessApi = taskIntegrationAccessApi;
        this.workflowStatusApi = workflowStatusApi;
        this.activityLogApi = activityLogApi;
        this.planningReviewAccessApi = planningReviewAccessApi;
        this.eventPublisher = eventPublisher;
    }

    public NotionIntegrationStatusResponse getStatus(UUID workspaceId) {
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        WorkspaceIntegrationEntity entity = integrationMapper.findByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION);
        return toStatusResponse(entity);
    }

    @Transactional
    public NotionIntegrationStatusResponse upsertNotionIntegration(
            UUID workspaceId,
            UpsertNotionIntegrationRequest request
    ) {
        CurrentUser user = requireWorkspaceAdmin(workspaceId);
        if (!cryptoService.isEncryptionAvailable()) {
            throw new ConflictException(
                    "Integration encryption key is not configured on this server (set INTEGRATION_ENCRYPTION_KEY)");
        }

        String rawToken = request.token().trim();
        String defaultParentPageId = null;
        if (request.defaultParentPageId() != null && !request.defaultParentPageId().isBlank()) {
            defaultParentPageId = NotionApiClient.normalizePageId(request.defaultParentPageId());
        }

        String externalWorkspaceName = request.externalWorkspaceName() != null
                && !request.externalWorkspaceName().isBlank()
                ? request.externalWorkspaceName().trim()
                : null;

        boolean shouldVerify = request.verifyConnection() == null || request.verifyConnection();
        if (shouldVerify) {
            String verifiedName = notionApiClient.verifyConnection(rawToken);
            if (externalWorkspaceName == null && verifiedName != null) {
                externalWorkspaceName = verifiedName;
            }
        }

        String encrypted = cryptoService.encrypt(rawToken);
        String maskedHint = cryptoService.maskToken(rawToken);
        Instant now = Instant.now();

        WorkspaceIntegrationEntity existing = integrationMapper.findByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION);
        UUID entityId;
        if (existing == null) {
            WorkspaceIntegrationEntity created = new WorkspaceIntegrationEntity();
            created.setWorkspaceId(workspaceId);
            created.setProvider(PROVIDER_NOTION);
            created.setAuthMode(AUTH_MODE_INTERNAL_TOKEN);
            created.setEncryptedCredentials(encrypted);
            created.setMaskedHint(maskedHint);
            created.setExternalWorkspaceName(externalWorkspaceName);
            created.setDefaultParentPageId(defaultParentPageId);
            integrationMapper.insert(created);
            entityId = created.getId();
        } else {
            integrationMapper.updateCredentialsByWorkspaceAndProvider(
                    workspaceId,
                    PROVIDER_NOTION,
                    AUTH_MODE_INTERNAL_TOKEN,
                    encrypted,
                    maskedHint,
                    externalWorkspaceName,
                    defaultParentPageId,
                    now
            );
            entityId = existing.getId();
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("provider", PROVIDER_NOTION);
        summary.put("maskedHint", maskedHint);
        if (externalWorkspaceName != null) {
            summary.put("externalWorkspaceName", externalWorkspaceName);
        }
        activityLogApi.recordUserRestActivity(
                workspaceId, user.id(), "integration.notion_connected", "workspace", entityId, summary);
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "integration", entityId, "integration.notion_connected"));

        return toStatusResponse(integrationMapper.findByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION));
    }

    @Transactional
    public void disconnectNotion(UUID workspaceId) {
        CurrentUser user = requireWorkspaceAdmin(workspaceId);
        WorkspaceIntegrationEntity existing = integrationMapper.findByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION);
        if (existing == null) {
            throw new ResourceNotFoundException("Notion integration is not connected for this workspace");
        }
        integrationMapper.deleteByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION);
        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "integration.notion_disconnected",
                "workspace",
                existing.getId(),
                Map.of("provider", PROVIDER_NOTION, "maskedHint", existing.getMaskedHint())
        );
        eventPublisher.publishEvent(WorkspaceChangedEvent.fromCurrentActor(
                workspaceId, "integration", existing.getId(), "integration.notion_disconnected"));
    }

    public List<NotionPageSummaryResponse> searchPages(UUID workspaceId, NotionSearchRequest request) {
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        String token = requireDecryptedToken(workspaceId);
        String query = request != null ? request.query() : null;
        int pageSize = request != null && request.pageSize() != null ? request.pageSize() : 20;
        return notionApiClient.searchPages(token, query, pageSize);
    }

    public NotionPagePreviewResponse previewResource(UUID workspaceId, UUID resourceId) {
        workspaceAccessApi.requireWorkspaceRead(workspaceId, currentUserProvider.requireCurrentUser().id());
        TaskIntegrationAccessApi.ExternalResourceSnapshot resource =
                taskIntegrationAccessApi.requireExternalResource(workspaceId, resourceId);
        String pageId = NotionApiClient.extractPageIdFromNotionUrl(resource.url());
        String token = requireDecryptedToken(workspaceId);
        return notionApiClient.fetchPagePreview(token, resourceId, pageId, resource.url());
    }

    @Transactional
    public NotionArchiveResultResponse archiveTaskToNotion(
            UUID workspaceId,
            UUID taskId,
            ArchiveTaskToNotionRequest request
    ) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceWrite(workspaceId, user.id());
        WorkspaceIntegrationEntity integration = requireIntegrationEntity(workspaceId);
        String token = cryptoService.decrypt(integration.getEncryptedCredentials());

        String rawParentPageId = request != null && request.parentPageId() != null && !request.parentPageId().isBlank()
                ? request.parentPageId()
                : integration.getDefaultParentPageId();
        if (rawParentPageId == null || rawParentPageId.isBlank()) {
            throw new IllegalArgumentException(
                    "parentPageId is required when no defaultParentPageId is configured on the Notion integration");
        }
        String parentPageId = NotionApiClient.normalizePageId(rawParentPageId);

        TaskIntegrationAccessApi.TaskArchiveSnapshot task =
                taskIntegrationAccessApi.requireTaskForArchive(workspaceId, taskId);
        WorkflowStatusView status = workflowStatusApi.findStatusById(workspaceId, task.statusId());
        String statusName = status != null ? status.name() : "Unknown";

        List<ActivityLogResponse> comments = activityLogApi.listRecentTaskComments(workspaceId, taskId, 20);
        List<PlanningReviewAccessApi.TaskReviewSnapshot> reviews =
                planningReviewAccessApi.listReviewsForTask(workspaceId, taskId, 20);

        String archiveTitle = task.identifier() + " " + task.title();
        List<Map<String, Object>> blocks = buildArchiveBlocks(task, statusName, comments, reviews);

        NotionApiClient.CreatedNotionPage created = notionApiClient.createArchivePage(
                token, parentPageId, archiveTitle, blocks);

        UUID createdResourceId = taskIntegrationAccessApi.attachNoteResourceToTask(
                workspaceId, taskId, "Notion: " + archiveTitle, created.pageUrl());

        activityLogApi.recordUserRestActivity(
                workspaceId,
                user.id(),
                "task.archived_to_notion",
                "task",
                taskId,
                Map.of(
                        "identifier", task.identifier(),
                        "notionPageId", created.pageId(),
                        "createdResourceId", createdResourceId.toString()
                )
        );

        return new NotionArchiveResultResponse(
                taskId,
                created.pageId(),
                created.pageUrl(),
                archiveTitle,
                createdResourceId
        );
    }

    private List<Map<String, Object>> buildArchiveBlocks(
            TaskIntegrationAccessApi.TaskArchiveSnapshot task,
            String statusName,
            List<ActivityLogResponse> comments,
            List<PlanningReviewAccessApi.TaskReviewSnapshot> reviews
    ) {
        List<Map<String, Object>> blocks = new ArrayList<>();
        StringBuilder meta = new StringBuilder();
        meta.append("Task: ").append(task.identifier())
                .append(" | Status: ").append(statusName)
                .append(" | Priority: ").append(task.priority() != null ? task.priority() : "none");
        if (task.nodeName() != null && !task.nodeName().isBlank()) {
            meta.append(" | Node: ").append(task.nodeName());
        }
        if (task.dueDate() != null) {
            meta.append(" | Due: ").append(task.dueDate());
        }
        blocks.add(NotionApiClient.paragraphBlock(meta.toString()));

        if (task.description() != null && !task.description().isBlank()) {
            blocks.add(NotionApiClient.heading2Block("Description"));
            for (String para : task.description().split("\\R{2,}")) {
                String trimmed = para.trim();
                if (!trimmed.isEmpty()) {
                    blocks.add(NotionApiClient.paragraphBlock(trimmed));
                }
            }
        }

        if (!comments.isEmpty()) {
            blocks.add(NotionApiClient.heading2Block("Progress Comments"));
            for (ActivityLogResponse c : comments) {
                Object bodyObj = c.summary() != null ? c.summary().get("body") : null;
                String body = bodyObj != null ? String.valueOf(bodyObj).trim() : "";
                if (!body.isEmpty()) {
                    blocks.add(NotionApiClient.bulletBlock(body));
                }
            }
        }

        if (!reviews.isEmpty()) {
            blocks.add(NotionApiClient.heading2Block("Learning Reviews"));
            for (PlanningReviewAccessApi.TaskReviewSnapshot r : reviews) {
                String line = "[" + r.outcome() + "] " + (r.note() != null ? r.note().trim() : "");
                if (r.nextReviewDate() != null) {
                    line += " (next review: " + r.nextReviewDate() + ")";
                }
                blocks.add(NotionApiClient.bulletBlock(line.trim()));
            }
        }
        return blocks;
    }

    private WorkspaceIntegrationEntity requireIntegrationEntity(UUID workspaceId) {
        WorkspaceIntegrationEntity entity = integrationMapper.findByWorkspaceAndProvider(workspaceId, PROVIDER_NOTION);
        if (entity == null) {
            throw new ConflictException("Notion integration is not connected for this workspace");
        }
        return entity;
    }

    private String requireDecryptedToken(UUID workspaceId) {
        WorkspaceIntegrationEntity entity = requireIntegrationEntity(workspaceId);
        return cryptoService.decrypt(entity.getEncryptedCredentials());
    }

    private NotionIntegrationStatusResponse toStatusResponse(WorkspaceIntegrationEntity entity) {
        boolean encryptionAvailable = cryptoService.isEncryptionAvailable();
        if (entity == null) {
            return new NotionIntegrationStatusResponse(
                    encryptionAvailable, false, null, null, null, null, null);
        }
        return new NotionIntegrationStatusResponse(
                encryptionAvailable,
                true,
                entity.getAuthMode(),
                entity.getMaskedHint(),
                entity.getExternalWorkspaceName(),
                entity.getDefaultParentPageId(),
                entity.getUpdatedAt()
        );
    }

    private CurrentUser requireWorkspaceAdmin(UUID workspaceId) {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceAccessApi.requireWorkspaceAdmin(workspaceId, user.id());
        return user;
    }
}
