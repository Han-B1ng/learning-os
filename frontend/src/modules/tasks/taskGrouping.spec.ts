import { describe, expect, it } from 'vitest'
import type { SavedViewResponse, TaskResponse, WorkflowStatusResponse } from '@/api/types'
import {
  buildSavedViewConfig,
  DEFAULT_TASK_FILTERS,
  filterTasks,
  groupTasks,
  isTaskUnblocked,
  parseSavedViewConfig,
} from './taskGrouping'

const statuses: WorkflowStatusResponse[] = [
  { id: 'st-backlog', scopeNodeId: null, name: '待整理', category: 'backlog', color: null, isDefault: true, sort: 0 },
  { id: 'st-todo', scopeNodeId: null, name: '待办', category: 'todo', color: null, isDefault: false, sort: 1 },
  { id: 'st-progress', scopeNodeId: null, name: '进行中', category: 'in_progress', color: null, isDefault: false, sort: 2 },
  { id: 'st-review', scopeNodeId: null, name: '待验收', category: 'review', color: null, isDefault: false, sort: 3 },
  { id: 'st-done', scopeNodeId: null, name: '已完成', category: 'done', color: null, isDefault: false, sort: 4 },
]

function makeTask(overrides: Partial<TaskResponse>): TaskResponse {
  return {
    id: 't-1',
    workspaceId: 'ws-1',
    nodeId: 'n-sql',
    nodeName: 'SQL 深入',
    parentTaskId: null,
    taskNumber: 1,
    identifier: 'LOS-001',
    title: '默认任务',
    description: null,
    statusId: 'st-todo',
    priority: 'medium',
    startDate: null,
    dueDate: null,
    snoozedUntil: null,
    isBlocked: false,
    sort: 0,
    archivedAt: null,
    deletedAt: null,
    version: 1,
    createdAt: '2026-11-28T00:00:00Z',
    updatedAt: '2026-11-28T00:00:00Z',
    ...overrides,
  }
}

describe('taskGrouping pure helpers', () => {
  const now = new Date(2026, 10, 30, 10, 0, 0) // 2026-11-30

  const sampleTasks: TaskResponse[] = [
    makeTask({ id: 't-1', statusId: 'st-progress', priority: 'high', isBlocked: true, dueDate: '2026-11-30', nodeId: 'n-sql', nodeName: 'SQL 深入' }),
    makeTask({ id: 't-2', statusId: 'st-review', priority: 'urgent', isBlocked: false, dueDate: '2026-12-01', nodeId: 'n-os', nodeName: '进程管理' }),
    makeTask({ id: 't-3', statusId: 'st-todo', priority: 'low', isBlocked: false, dueDate: '2026-11-25', nodeId: 'n-net', nodeName: '网络协议' }),
    makeTask({ id: 't-sub', parentTaskId: 't-1', statusId: 'st-todo', priority: 'none' }),
    makeTask({ id: 't-arch', statusId: 'st-done', priority: 'medium', archivedAt: '2026-11-20T00:00:00Z' }),
  ]

  it('filters out subtasks and archived tasks by default, and respects onlyUnblocked + dueFilter', () => {
    const base = filterTasks(sampleTasks, DEFAULT_TASK_FILTERS, now)
    expect(base.map((t) => t.id)).toEqual(['t-1', 't-2', 't-3'])

    const unblocked = filterTasks(sampleTasks, { ...DEFAULT_TASK_FILTERS, onlyUnblocked: true }, now)
    expect(unblocked.every(isTaskUnblocked)).toBe(true)
    expect(unblocked.map((t) => t.id)).toEqual(['t-2', 't-3'])

    const weekOnly = filterTasks(sampleTasks, { ...DEFAULT_TASK_FILTERS, dueFilter: 'week' }, now)
    expect(weekOnly.map((t) => t.id)).toEqual(['t-1', 't-2'])

    const overdueOnly = filterTasks(sampleTasks, { ...DEFAULT_TASK_FILTERS, dueFilter: 'overdue' }, now)
    expect(overdueOnly.map((t) => t.id)).toEqual(['t-3'])

    const withArchived = filterTasks(sampleTasks, { ...DEFAULT_TASK_FILTERS, showArchived: true }, now)
    expect(withArchived.map((t) => t.id)).toEqual(['t-1', 't-2', 't-3', 't-arch'])
  })

  it('groups tasks by status, node, and priority cleanly', () => {
    const active = filterTasks(sampleTasks, DEFAULT_TASK_FILTERS, now)

    const byStatus = groupTasks(active, 'status', statuses)
    expect(byStatus.map((g) => g.label)).toEqual(['待验收', '进行中', '待办'])

    const byPriority = groupTasks(active, 'priority', statuses)
    expect(byPriority.map((g) => g.priority)).toEqual(['urgent', 'high', 'low'])

    const colorMap = new Map([['n-sql', 'blue' as const], ['n-os', 'yellow' as const]])
    const byNode = groupTasks(active, 'node', statuses, colorMap)
    expect(byNode).toHaveLength(3)
    expect(byNode.find((g) => g.nodeId === 'n-sql')?.colorVar).toBe('var(--status-blue)')
    expect(byNode.find((g) => g.nodeId === 'n-os')?.colorVar).toBe('var(--status-yellow)')
  })

  it('round-trips SavedView filterConfig and displayConfig', () => {
    const built = buildSavedViewConfig(
      { ...DEFAULT_TASK_FILTERS, priority: 'high', onlyUnblocked: true, dueFilter: 'week' },
      'node',
    )
    const fakeView: SavedViewResponse = {
      id: 'v-1',
      workspaceId: 'ws-1',
      name: '本周高优未阻塞',
      icon: null,
      sort: 0,
      filterConfig: built.filterConfig,
      displayConfig: built.displayConfig,
      createdAt: '2026-11-30T00:00:00Z',
      updatedAt: '2026-11-30T00:00:00Z',
    }
    const parsed = parseSavedViewConfig(fakeView)
    expect(parsed.groupBy).toBe('node')
    expect(parsed.filters.priority).toBe('high')
    expect(parsed.filters.onlyUnblocked).toBe(true)
    expect(parsed.filters.dueFilter).toBe('week')
  })
})
