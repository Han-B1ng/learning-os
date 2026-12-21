package com.learningos.mcp.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "MCP")
@RestController
@RequestMapping("/api/v1/mcp/skill.md")
public class PublicMcpSkillController {

    @Operation(summary = "Download the official Learning OS Agent Skill")
    @ApiResponse(responseCode = "200", description = "UTF-8 Agent Skill Markdown",
            content = @Content(mediaType = "text/markdown", schema = @Schema(type = "string")))
    @GetMapping(produces = "text/markdown;charset=UTF-8")
    public Resource downloadLearningOsSkill() {
        return new ClassPathResource("skills/learning-os/SKILL.md");
    }
}
