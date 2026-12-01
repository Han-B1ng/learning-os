import { describe, expect, it } from 'vitest'
import type { SavedViewResponse, TaskResponse } from '@/api/types'
import { buildSavedViewConfig, DEFAULT_TASK_FILTERS, filterTasks, parseSavedViewConfig } from '@/modules/tasks/taskGrouping'

function task(id: string, nodeId: string | null, extra: Partial<TaskResponse> = {}) {
  return { id, nodeId, dueDate: '2026-12-02', parentTaskId: null, archivedAt: null, ...extra } as TaskResponse
}

describe('saved view configuration', () => {
  it('round-trips node scope, date range and board display', () => {
    const filters = { ...DEFAULT_TASK_FILTERS, nodeId: 'network', includeSubtree: true,
      dueFilter: 'range' as const, dueFrom: '2026-12-01', dueTo: '2026-12-07', showArchived: true }
    const config = buildSavedViewConfig(filters, 'priority', 'board')
    expect(parseSavedViewConfig(config as SavedViewResponse)).toEqual({ filters, groupBy: 'priority', displayMode: 'board' })
    const list = buildSavedViewConfig(DEFAULT_TASK_FILTERS, 'status')
    expect(parseSavedViewConfig(list as SavedViewResponse)).toEqual({
      filters: DEFAULT_TASK_FILTERS, groupBy: 'status', displayMode: 'list',
    })
  })

  it('isolates direct nodes and can include the entire descendant tree', () => {
    const parents = new Map([['root', null], ['other', null], ['child', 'root'], ['grandchild', 'child']])
    const tasks = [task('1', 'root'), task('2', 'child'), task('3', 'grandchild'), task('4', 'other'), task('5', null)]
    const filters = { ...DEFAULT_TASK_FILTERS, nodeId: 'root' }
    expect(filterTasks(tasks, filters, undefined, parents).map(row => row.id)).toEqual(['1'])
    expect(filterTasks(tasks, { ...filters, includeSubtree: true }, undefined, parents).map(row => row.id)).toEqual(['1', '2', '3'])
    expect(filterTasks(tasks, { ...filters, nodeId: 'missing', includeSubtree: true }, undefined, parents)).toEqual([])
  })

  it('applies inclusive date bounds with archived, unblocked and top-level rules', () => {
    const tasks = [
      task('early', 'root', { dueDate: '2026-12-01' }),
      task('edge', 'root', { dueDate: '2026-12-02' }),
      task('archived', 'root', { archivedAt: '2026-12-02' }),
      task('blocked', 'root', { isBlocked: true }),
      task('subtask', 'root', { parentTaskId: 'edge' }),
      task('undated', 'root', { dueDate: null }),
    ]
    const filters = { ...DEFAULT_TASK_FILTERS, dueFilter: 'range' as const, dueFrom: '2026-12-02', dueTo: '2026-12-02', onlyUnblocked: true }
    expect(filterTasks(tasks, filters).map(row => row.id)).toEqual(['edge'])
    expect(filterTasks(tasks, { ...filters, showArchived: true }).map(row => row.id)).toEqual(['edge', 'archived'])
  })
})
