package com.learningos.mcp.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.learningos.common.identity.RequestActor;
import com.learningos.common.identity.RequestActorContext;
import com.learningos.mcp.service.AiConnectionService;
import com.learningos.mcp.service.McpServerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * MCP Streamable HTTP (JSON-RPC 2.0) endpoint.
 * Always requires a valid {@code Authorization: Bearer los_mcp_...} AI Connection token in every profile.
 */
@Tag(name = "MCP", description = "MCP Streamable HTTP (JSON-RPC 2.0) endpoint for external AI connections")
@RestController
@RequestMapping("/mcp")
public class McpController {

    private final AiConnectionService aiConnectionService;
    private final McpServerService mcpServerService;

    public McpController(AiConnectionService aiConnectionService, McpServerService mcpServerService) {
        this.aiConnectionService = aiConnectionService;
        this.mcpServerService = mcpServerService;
    }

    @Operation(summary = "Handle an MCP Streamable HTTP JSON-RPC 2.0 request (requires AI Connection Bearer token)")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleMcpRequest(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader,
            @RequestBody(required = false) JsonNode payload
    ) {
        RequestActor actor = aiConnectionService.authenticateBearerToken(authorizationHeader);
        Map<String, Object> response = RequestActorContext.runAs(
                actor,
                () -> mcpServerService.handleRequest(payload, actor)
        );
        if (response == null) {
            return ResponseEntity.status(HttpStatus.ACCEPTED).build();
        }
        return ResponseEntity.ok(response);
    }
}
