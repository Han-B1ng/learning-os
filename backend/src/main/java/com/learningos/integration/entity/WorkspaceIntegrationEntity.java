package com.learningos.integration.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.Instant;
import java.util.UUID;

@TableName("workspace_integrations")
public class WorkspaceIntegrationEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;

    private UUID workspaceId;

    private String provider;

    private String authMode;

    private String encryptedCredentials;

    private String maskedHint;

    private String externalWorkspaceName;

    private String defaultParentPageId;

    @TableField(fill = FieldFill.INSERT)
    private Instant createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updatedAt;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(UUID workspaceId) {
        this.workspaceId = workspaceId;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getAuthMode() {
        return authMode;
    }

    public void setAuthMode(String authMode) {
        this.authMode = authMode;
    }

    public String getEncryptedCredentials() {
        return encryptedCredentials;
    }

    public void setEncryptedCredentials(String encryptedCredentials) {
        this.encryptedCredentials = encryptedCredentials;
    }

    public String getMaskedHint() {
        return maskedHint;
    }

    public void setMaskedHint(String maskedHint) {
        this.maskedHint = maskedHint;
    }

    public String getExternalWorkspaceName() {
        return externalWorkspaceName;
    }

    public void setExternalWorkspaceName(String externalWorkspaceName) {
        this.externalWorkspaceName = externalWorkspaceName;
    }

    public String getDefaultParentPageId() {
        return defaultParentPageId;
    }

    public void setDefaultParentPageId(String defaultParentPageId) {
        this.defaultParentPageId = defaultParentPageId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
