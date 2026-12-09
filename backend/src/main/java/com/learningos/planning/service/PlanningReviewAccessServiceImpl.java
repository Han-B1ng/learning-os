package com.learningos.planning.service;

import com.learningos.planning.api.PlanningReviewAccessApi;
import com.learningos.planning.mapper.ReviewRecordMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class PlanningReviewAccessServiceImpl implements PlanningReviewAccessApi {

    private final ReviewRecordMapper reviewRecordMapper;

    public PlanningReviewAccessServiceImpl(ReviewRecordMapper reviewRecordMapper) {
        this.reviewRecordMapper = reviewRecordMapper;
    }

    @Override
    public List<TaskReviewSnapshot> listReviewsForTask(UUID workspaceId, UUID taskId, int limit) {
        int clamped = Math.max(1, Math.min(limit, 50));
        return reviewRecordMapper.findFiltered(workspaceId, null, taskId, null, clamped).stream()
                .map(r -> new TaskReviewSnapshot(
                        r.getReviewedAt(),
                        r.getOutcome(),
                        r.getNote(),
                        r.getNextReviewDate()
                ))
                .toList();
    }
}
