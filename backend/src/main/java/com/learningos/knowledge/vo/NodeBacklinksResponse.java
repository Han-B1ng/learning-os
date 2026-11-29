package com.learningos.knowledge.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Aggregated backlinks (explicit links and [[NodeName]] mentions) for a knowledge node")
public record NodeBacklinksResponse(
        UUID nodeId,
        String nodeName,
        List<BacklinkNodeItem> linkedNodes,
        List<BacklinkTaskItem> linkedTasks,
        List<BacklinkNodeItem> mentionedByNodes,
        List<BacklinkTaskItem> mentionedByTasks
) {
}
