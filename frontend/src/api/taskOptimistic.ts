import type { QueryClient, QueryKey } from '@tanstack/vue-query'
import type { TaskDetailResponse, TaskResponse, UpdateTaskRequest, UUID } from './types'

export interface TaskQuerySnapshots {
  lists: [QueryKey, TaskResponse[] | undefined][]
  details: [QueryKey, TaskDetailResponse | undefined][]
}

export function patchTaskItem<T extends TaskResponse>(task: T, patch: UpdateTaskRequest): T {
  return {
    ...task,
    ...(patch.title !== undefined ? { title: patch.title } : {}),
    ...(patch.description !== undefined ? { description: patch.description } : {}),
    ...(patch.statusId !== undefined ? { statusId: patch.statusId } : {}),
    ...(patch.priority !== undefined ? { priority: patch.priority } : {}),
    ...(patch.startDate !== undefined ? { startDate: patch.startDate } : {}),
    ...(patch.dueDate !== undefined ? { dueDate: patch.dueDate } : {}),
    ...(patch.sort !== undefined ? { sort: patch.sort } : {}),
    ...(patch.clearSnooze
      ? { snoozedUntil: null }
      : patch.snoozedUntil !== undefined
        ? { snoozedUntil: patch.snoozedUntil }
        : {}),
  }
}

export function applyOptimisticTaskUpdate(
  client: QueryClient,
  workspaceId: UUID,
  taskId: UUID,
  patch: UpdateTaskRequest,
): TaskQuerySnapshots {
  const listFilter = { queryKey: ['workspaces', workspaceId, 'tasks'] as const }
  const detailFilter = { queryKey: ['workspaces', workspaceId, 'task-detail'] as const }

  const lists = client.getQueriesData<TaskResponse[]>(listFilter)
  const details = client.getQueriesData<TaskDetailResponse>(detailFilter)

  for (const [key, rows] of lists) {
    if (!rows) continue
    let changed = false
    const next = rows.map((row) => {
      if (row.id !== taskId) return row
      changed = true
      return patchTaskItem(row, patch)
    })
    if (changed) {
      client.setQueryData(key, next)
    }
  }

  for (const [key, detail] of details) {
    if (!detail) continue
    if (detail.id === taskId) {
      client.setQueryData(key, patchTaskItem(detail, patch))
    } else if (detail.subtasks?.some((sub) => sub.id === taskId)) {
      client.setQueryData<TaskDetailResponse>(key, {
        ...detail,
        subtasks: detail.subtasks.map((sub) => (sub.id === taskId ? patchTaskItem(sub, patch) : sub)),
      })
    }
  }

  return { lists, details }
}

export function syncConfirmedTaskUpdate(
  client: QueryClient,
  workspaceId: UUID,
  confirmed: TaskResponse,
): void {
  const listFilter = { queryKey: ['workspaces', workspaceId, 'tasks'] as const }
  const detailFilter = { queryKey: ['workspaces', workspaceId, 'task-detail'] as const }

  for (const [key, rows] of client.getQueriesData<TaskResponse[]>(listFilter)) {
    if (!rows?.some((row) => row.id === confirmed.id)) continue
    client.setQueryData<TaskResponse[]>(
      key,
      rows.map((row) => (row.id === confirmed.id ? { ...row, ...confirmed } : row)),
    )
  }

  for (const [key, detail] of client.getQueriesData<TaskDetailResponse>(detailFilter)) {
    if (!detail) continue
    if (detail.id === confirmed.id) {
      client.setQueryData<TaskDetailResponse>(key, { ...detail, ...confirmed })
    } else if (detail.subtasks?.some((sub) => sub.id === confirmed.id)) {
      client.setQueryData<TaskDetailResponse>(key, {
        ...detail,
        subtasks: detail.subtasks.map((sub) => (sub.id === confirmed.id ? { ...sub, ...confirmed } : sub)),
      })
    }
  }
}

export function rollbackOptimisticTaskUpdate(
  client: QueryClient,
  snapshots?: TaskQuerySnapshots,
): void {
  if (!snapshots) return
  for (const [key, rows] of snapshots.lists) {
    client.setQueryData(key, rows)
  }
  for (const [key, detail] of snapshots.details) {
    client.setQueryData(key, detail)
  }
}
