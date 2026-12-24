package com.learningos.workspace.controller;

import com.learningos.workspace.service.WorkspaceImportService;
import com.learningos.workspace.vo.WorkspaceImportResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/import")
public class WorkspaceImportController {

    private final WorkspaceImportService importService;

    public WorkspaceImportController(WorkspaceImportService importService) {
        this.importService = importService;
    }

    @Operation(summary = "Import a Markdown / Obsidian directory tree from a .zip archive or multiple .md files")
    @PostMapping(value = "/markdown", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public WorkspaceImportResponse importMarkdown(
            @PathVariable UUID workspaceId,
            @Parameter(description = "Optional .zip archive or single .md file")
            @RequestPart(value = "file", required = false) MultipartFile file,
            @Parameter(description = "Optional list of .md files with relative paths")
            @RequestPart(value = "files", required = false) List<MultipartFile> files,
            @Parameter(description = "When true, runs a read-only dry-run preview without modifying the workspace")
            @RequestParam(value = "preview", defaultValue = "false") boolean preview
    ) throws IOException {
        if (preview) {
            return importService.previewMarkdown(workspaceId, file, files);
        }
        return importService.executeMarkdownImport(workspaceId, file, files);
    }
}
