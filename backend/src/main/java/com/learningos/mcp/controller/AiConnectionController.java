package com.learningos.mcp.controller;

import com.learningos.mcp.dto.CreateAiConnectionRequest;
import com.learningos.mcp.service.AiConnectionService;
import com.learningos.mcp.vo.AiConnectionResponse;
import com.learningos.mcp.vo.CreateAiConnectionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "AI Connections", description = "User-managed independent revocable AI connections for MCP")
@RestController
@RequestMapping("/api/v1/ai-connections")
public class AiConnectionController {

    private final AiConnectionService aiConnectionService;

    public AiConnectionController(AiConnectionService aiConnectionService) {
        this.aiConnectionService = aiConnectionService;
    }

    @Operation(summary = "Create an AI Connection with scoped workspaces and permissions (returns plaintext token once)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateAiConnectionResponse createConnection(@Valid @RequestBody CreateAiConnectionRequest request) {
        return aiConnectionService.createConnection(request);
    }

    @Operation(summary = "List AI Connections owned by the current user (never exposes token or hash)")
    @GetMapping
    public List<AiConnectionResponse> listConnections() {
        return aiConnectionService.listConnections();
    }

    @Operation(summary = "Immediately revoke an AI Connection (idempotent)")
    @PostMapping("/{connectionId}/revoke")
    public AiConnectionResponse revokeConnection(@PathVariable UUID connectionId) {
        return aiConnectionService.revokeConnection(connectionId);
    }
}
