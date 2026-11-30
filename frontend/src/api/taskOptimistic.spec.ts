import { QueryClient } from '@tanstack/vue-query'
import { describe, expect, it } from 'vitest'
import type { TaskDetailResponse, TaskResponse } from './types'
import { applyOptimisticTaskUpdate, rollbackOptimisticTaskUpdate } from './taskOptimistic'

function makeTask(overrides: Partial<TaskResponse> = {}): TaskResponse {
  return {
    id: 'task-1',
    workspaceId: 'ws-1',
    nodeId: 'node-1',
    nodeName: 'SQL 深入',
    parentTaskId: null,
    taskNumber: 16,
    identifier: 'LOS-016',
    title: '数据库事务与 ACID',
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
    version: 3,
    createdAt: '2026-11-28T00:00:00Z',
    updatedAt: '2026-11-28T00:00:00Z',
    ...overrides,
  }
}

describe('task optimistic update & rollback', () => {
  it('optimistically updates status and priority across list and detail caches, then rolls back on error', () => {
    const client = new QueryClient()
    const listKey = ['workspaces', 'ws-1', 'tasks', { nodeId: 'node-1' }] as const
    const detailKey = ['workspaces', 'ws-1', 'task-detail', 'task-1'] as const

    const initialTask = makeTask()
    const initialDetail: TaskDetailResponse = {
      ...initialTask,
      blockedBy: [],
      blocking: [],
      linkedNodes: [],
      subtasks: [],
    }

    client.setQueryData(listKey, [initialTask])
    client.setQueryData(detailKey, initialDetail)

    const snapshots = applyOptimisticTaskUpdate(client, 'ws-1', 'task-1', {
      statusId: 'st-done',
      priority: 'high',
      version: 3,
    })

    expect(client.getQueryData<TaskResponse[]>(listKey)?.[0]).toMatchObject({
      statusId: 'st-done',
      priority: 'high',
    })
    expect(client.getQueryData<TaskDetailResponse>(detailKey)).toMatchObject({
      statusId: 'st-done',
      priority: 'high',
    })

    // Simulate API failure rollback
    rollbackOptimisticTaskUpdate(client, snapshots)

    expect(client.getQueryData<TaskResponse[]>(listKey)?.[0]).toMatchObject({
      statusId: 'st-todo',
      priority: 'medium',
    })
    expect(client.getQueryData<TaskDetailResponse>(detailKey)).toMatchObject({
      statusId: 'st-todo',
      priority: 'medium',
    })
  })
})
