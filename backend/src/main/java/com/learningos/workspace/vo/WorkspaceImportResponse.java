package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Result of a Markdown / Obsidian directory tree import or dry-run preview")
public record WorkspaceImportResponse(
        @Schema(description = "True when this response is a read-only dry-run preview")
        boolean preview,
        @Schema(description = "Number of knowledge nodes planned to be created")
        int nodesToCreate,
        @Schema(description = "Number of knowledge nodes actually created (0 during preview)")
        int nodesCreated,
        @Schema(description = "Number of existing knowledge nodes matched and reused")
        int nodesReused,
        @Schema(description = "Number of tasks planned to be created")
        int tasksToCreate,
        @Schema(description = "Number of tasks actually created (0 during preview)")
        int tasksCreated,
        @Schema(description = "Number of wikilinks planned to be wired")
        int linksToCreate,
        @Schema(description = "Number of wikilinks actually wired (0 during preview)")
        int linksCreated,
        @Schema(description = "Skipped non-Markdown or OS/hidden files")
        List<String> skippedFiles,
        @Schema(description = "Detailed list of planned or imported nodes and tasks")
        List<WorkspaceImportItem> items
) {
}
