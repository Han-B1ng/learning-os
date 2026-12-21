package com.learningos.workspace.controller;

import com.learningos.workspace.service.WorkspaceExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public class WorkspaceExportController {

    private final WorkspaceExportService exports;

    public WorkspaceExportController(WorkspaceExportService exports) {
        this.exports = exports;
    }

    @Operation(summary = "Download the workspace as a Markdown directory tree")
    @ApiResponse(responseCode = "200", description = "Workspace Markdown ZIP archive",
            headers = @Header(name = HttpHeaders.CONTENT_DISPOSITION, schema = @Schema(type = "string")),
            content = @Content(mediaType = "application/zip", schema = @Schema(type = "string", format = "binary")))
    @GetMapping(value = "/export.zip", produces = "application/zip")
    public ResponseEntity<byte[]> export(@PathVariable UUID workspaceId) throws IOException {
        var archive = exports.export(workspaceId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/zip"))
                .headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
                        .filename(archive.filename()).build()))
                .body(archive.content());
    }
}
