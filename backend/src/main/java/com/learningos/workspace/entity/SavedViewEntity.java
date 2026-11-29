package com.learningos.workspace.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.learningos.common.mybatis.JsonbTypeHandler;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@TableName(value = "saved_views", autoResultMap = true)
public class SavedViewEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;

    private UUID workspaceId;

    private String name;

    private String icon;

    @TableField(typeHandler = JsonbTypeHandler.class)
    private Map<String, Object> filterConfig;

    @TableField(typeHandler = JsonbTypeHandler.class)
    private Map<String, Object> displayConfig;

    private Integer sort;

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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public Map<String, Object> getFilterConfig() {
        return filterConfig;
    }

    public void setFilterConfig(Map<String, Object> filterConfig) {
        this.filterConfig = filterConfig;
    }

    public Map<String, Object> getDisplayConfig() {
        return displayConfig;
    }

    public void setDisplayConfig(Map<String, Object> displayConfig) {
        this.displayConfig = displayConfig;
    }

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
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
