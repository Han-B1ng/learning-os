package com.learningos.workspace.vo;

import java.util.UUID;

public record TeamResponse(UUID id, String name, String slug, String description, String icon,
                           String myRole, long memberCount, long workspaceCount) {}
