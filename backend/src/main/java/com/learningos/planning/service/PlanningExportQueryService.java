package com.learningos.planning.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.learningos.planning.api.PlanningExportQueryApi;
import com.learningos.planning.entity.LearningCycleEntity;
import com.learningos.planning.entity.LearningMilestoneEntity;
import com.learningos.planning.entity.ReviewRecordEntity;
import com.learningos.planning.mapper.LearningCycleMapper;
import com.learningos.planning.mapper.LearningMilestoneMapper;
import com.learningos.planning.mapper.ReviewRecordMapper;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PlanningExportQueryService implements PlanningExportQueryApi {

    private final LearningCycleMapper cycles;
    private final LearningMilestoneMapper milestones;
    private final ReviewRecordMapper reviews;

    public PlanningExportQueryService(LearningCycleMapper cycles, LearningMilestoneMapper milestones,
                                      ReviewRecordMapper reviews) {
        this.cycles = cycles;
        this.milestones = milestones;
        this.reviews = reviews;
    }

    @Override
    public Snapshot loadPlanning(UUID workspaceId) {
        return new Snapshot(
                cycles.selectList(Wrappers.lambdaQuery(LearningCycleEntity.class)
                                .eq(LearningCycleEntity::getWorkspaceId, workspaceId)
                                .orderByAsc(LearningCycleEntity::getStartDate, LearningCycleEntity::getId))
                        .stream().map(c -> new Cycle(c.getName(), c.getStatus(), c.getStartDate(), c.getEndDate())).toList(),
                milestones.selectList(Wrappers.lambdaQuery(LearningMilestoneEntity.class)
                                .eq(LearningMilestoneEntity::getWorkspaceId, workspaceId)
                                .orderByAsc(LearningMilestoneEntity::getSort, LearningMilestoneEntity::getId))
                        .stream().map(m -> new Milestone(m.getName(), m.getTargetDate(), m.getCompletedAt() != null)).toList(),
                reviews.selectList(Wrappers.lambdaQuery(ReviewRecordEntity.class)
                                .eq(ReviewRecordEntity::getWorkspaceId, workspaceId)
                                .orderByAsc(ReviewRecordEntity::getReviewedAt, ReviewRecordEntity::getId))
                        .stream().map(r -> new Review(r.getTaskId() != null ? r.getTaskId() : r.getNodeId(),
                                r.getOutcome(), r.getNote(), r.getReviewedAt())).toList());
    }
}
