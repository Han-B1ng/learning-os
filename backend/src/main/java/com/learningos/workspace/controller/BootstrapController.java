package com.learningos.workspace.controller;

import com.learningos.workspace.service.BootstrapService;
import com.learningos.workspace.vo.BootstrapResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Bootstrap", description = "1-RTT cold-start application bootstrap endpoint")
@RestController
@RequestMapping("/api/v1/bootstrap")
public class BootstrapController {

    private final BootstrapService bootstrapService;

    public BootstrapController(BootstrapService bootstrapService) {
        this.bootstrapService = bootstrapService;
    }

    @Operation(summary = "Load current session, workspaces, and active workspace initial data in one request")
    @GetMapping
    public ResponseEntity<BootstrapResponse> bootstrap(
            @RequestParam(name = "workspaceId", required = false) UUID workspaceId
    ) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(bootstrapService.loadBootstrap(workspaceId));
    }
}
