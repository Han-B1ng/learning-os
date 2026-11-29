package com.learningos.task.vo;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "Brief task reference used in dependency lists (blockedBy / blocking)")
public record TaskBriefResponse(
        UUID id,
        String identifier,
        String title,
        UUID statusId,
        String statusCategory
) {
}
