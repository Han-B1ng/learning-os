package com.learningos.workspace.vo;

import java.util.UUID;

public record WorkspaceGroupResponse(UUID id, UUID ownerUserId, UUID teamId, String name, int sort) {}
