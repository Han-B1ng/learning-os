package com.learningos.graph.mapper;

import java.time.Instant;
import java.util.UUID;

public class GraphNodeStatsRow {

    private UUID id;
    private UUID parentId;
    private String name;
    private String icon;
    private Integer sort;
    private boolean isFavorite;
    private Double pinnedX;
    private Double pinnedY;
    private Instant archivedAt;
    private long effectiveTaskCount;
    private long doneCount;
    private long inProgressCount;
    private long reviewCount;
    private long backlogCount;
    private long todoCount;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getParentId() {
        return parentId;
    }

    public void setParentId(UUID parentId) {
        this.parentId = parentId;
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

    public Integer getSort() {
        return sort;
    }

    public void setSort(Integer sort) {
        this.sort = sort;
    }

    public boolean isFavorite() {
        return isFavorite;
    }

    public void setFavorite(boolean favorite) {
        isFavorite = favorite;
    }

    public Double getPinnedX() {
        return pinnedX;
    }

    public void setPinnedX(Double pinnedX) {
        this.pinnedX = pinnedX;
    }

    public Double getPinnedY() {
        return pinnedY;
    }

    public void setPinnedY(Double pinnedY) {
        this.pinnedY = pinnedY;
    }

    public Instant getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(Instant archivedAt) {
        this.archivedAt = archivedAt;
    }

    public long getEffectiveTaskCount() {
        return effectiveTaskCount;
    }

    public void setEffectiveTaskCount(long effectiveTaskCount) {
        this.effectiveTaskCount = effectiveTaskCount;
    }

    public long getDoneCount() {
        return doneCount;
    }

    public void setDoneCount(long doneCount) {
        this.doneCount = doneCount;
    }

    public long getInProgressCount() {
        return inProgressCount;
    }

    public void setInProgressCount(long inProgressCount) {
        this.inProgressCount = inProgressCount;
    }

    public long getReviewCount() {
        return reviewCount;
    }

    public void setReviewCount(long reviewCount) {
        this.reviewCount = reviewCount;
    }

    public long getBacklogCount() {
        return backlogCount;
    }

    public void setBacklogCount(long backlogCount) {
        this.backlogCount = backlogCount;
    }

    public long getTodoCount() {
        return todoCount;
    }

    public void setTodoCount(long todoCount) {
        this.todoCount = todoCount;
    }
}
