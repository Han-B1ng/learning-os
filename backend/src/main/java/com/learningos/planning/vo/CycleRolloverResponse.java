package com.learningos.planning.vo;

import java.util.UUID;

public record CycleRolloverResponse(
        UUID sourceCycleId,
        UUID targetCycleId,
        int rolledOverCount,
        String sourceStatus
) {
}
