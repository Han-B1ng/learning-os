package com.learningos.planning.api;

import com.learningos.planning.vo.LearningCycleResponse;

import java.util.List;
import java.util.UUID;

/**
 * Public read-only interface of the planning module for loading workspace learning cycles.
 */
public interface PlanningCycleQueryApi {

    List<LearningCycleResponse> listCycles(UUID workspaceId);
}
