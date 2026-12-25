package com.learningos.workspace.vo;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Single planned or imported entity from a Markdown / Obsidian directory import")
public record WorkspaceImportItem(
        @Schema(description = "Normalized relative path within the imported tree")
        String path,
        @Schema(description = "Item kind", allowableValues = {"node", "node_description", "task", "inbox_task"})
        String kind,
        @Schema(description = "Node name or task title")
        String name,
        @Schema(description = "Parent folder path, or empty string for root")
        String folderPath,
        @Schema(description = "True when an existing knowledge node was matched and reused")
        boolean reused
) {
}
