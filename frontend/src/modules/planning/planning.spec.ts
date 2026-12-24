import { describe, expect, it } from 'vitest'
import type { LearningCycleResponse, LearningMilestoneResponse, TaskResponse } from '@/api/types'
import { planningQueryKeys } from './queries'
import {
  addDaysIsoDate,
  computeSpanPercent,
  computeTimelineWindow,
  CYCLE_STATUS_META,
  REVIEW_OUTCOME_META,
} from './timelineUtils'

describe('planning module utilities and query keys', () => {
  it('builds consistent workspace-scoped query keys aligned with SSE invalidation', () => {
    expect(planningQueryKeys.planningRoot('ws-1')).toEqual(['workspaces', 'ws-1', 'planning'])
    expect(planningQueryKeys.cycles('ws-1')).toEqual(['workspaces', 'ws-1', 'planning', 'cycles'])
    expect(planningQueryKeys.milestones('ws-1')).toEqual(['workspaces', 'ws-1', 'planning', 'milestones'])
    expect(planningQueryKeys.reviewSummary('ws-1')).toEqual(['workspaces', 'ws-1', 'planning', 'review-summary'])
    expect(planningQueryKeys.reviewsRoot('ws-1')).toEqual(['workspaces', 'ws-1', 'reviews'])
    expect(planningQueryKeys.reviews('ws-1', { dueBefore: '2026-12-08' })).toEqual([
      'workspaces',
      'ws-1',
      'reviews',
      { dueBefore: '2026-12-08' },
    ])
  })

  it('adds days accurately across month boundaries', () => {
    expect(addDaysIsoDate('2026-12-28', 7)).toBe('2027-01-04')
    expect(addDaysIsoDate('2026-12-08', 3)).toBe('2026-12-11')
    expect(addDaysIsoDate('2026-12-08', 14)).toBe('2026-12-22')
  })

  it('computes timeline window and clamped span percentages for cycles, milestones, and dated tasks', () => {
    const cycles: LearningCycleResponse[] = [
      {
        id: 'c-1',
        workspaceId: 'ws-1',
        name: 'Sprint 1',
        goal: 'Finish Raft',
        startDate: '2026-12-01',
        endDate: '2026-12-14',
        status: 'active',
        totalTaskCount: 3,
        doneTaskCount: 1,
        tasks: [],
        version: 0,
        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-01T00:00:00Z',
      },
    ]
    const milestones: LearningMilestoneResponse[] = [
      {
        id: 'm-1',
        workspaceId: 'ws-1',
        name: 'Raft Checkpoint',
        description: null,
        targetDate: '2026-12-20',
        completedAt: null,
        completed: false,
        sort: 0,
        totalTaskCount: 1,
        doneTaskCount: 1,
        tasks: [],
        version: 0,
        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-01T00:00:00Z',
      },
    ]
    const tasks: TaskResponse[] = [
      {
        id: 't-1',
        workspaceId: 'ws-1',
        taskNumber: 1,
        identifier: 'LOS-1',
        nodeId: 'n-1',
        nodeName: 'Consensus',
        parentTaskId: null,
        title: 'Leader Election',
        description: null,
        statusId: 's-1',
        priority: 'high',
        startDate: '2026-12-05',
        dueDate: '2026-12-12',
        snoozedUntil: null,
        isBlocked: false,
        sort: 0,
        archivedAt: null,
        deletedAt: null,
        version: 0,
        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-01T00:00:00Z',
      },
    ]

    const win = computeTimelineWindow(cycles, milestones, tasks, '2026-12-08')
    expect(win.totalDays).toBeGreaterThanOrEqual(14)
    expect(win.todayPct).not.toBeNull()
    expect(win.todayPct!).toBeGreaterThan(0)
    expect(win.todayPct!).toBeLessThan(100)
    expect(win.ticks).toHaveLength(7)

    const cycleSpan = computeSpanPercent(win, '2026-12-01', '2026-12-14')
    expect(cycleSpan).not.toBeNull()
    expect(cycleSpan!.leftPct).toBeGreaterThanOrEqual(0)
    expect(cycleSpan!.widthPct).toBeGreaterThan(10)

    const milestoneAnchor = computeSpanPercent(win, '2026-12-20', '2026-12-20')
    expect(milestoneAnchor).not.toBeNull()
    expect(milestoneAnchor!.leftPct).toBeGreaterThan(cycleSpan!.leftPct)

    expect(computeSpanPercent(win, null, null)).toBeNull()
  })

  it('exposes complete status and outcome metadata labels', () => {
    expect(Object.keys(CYCLE_STATUS_META).sort()).toEqual(['active', 'completed', 'upcoming'])
    expect(Object.keys(REVIEW_OUTCOME_META).sort()).toEqual(['fuzzy', 'revisit', 'solid'])
  })
})
