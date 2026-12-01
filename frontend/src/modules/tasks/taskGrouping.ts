import type {
  GraphColorKey,
  SavedViewResponse,
  TaskPriority,
  TaskResponse,
  UUID,
  WorkflowStatusCategory,
  WorkflowStatusResponse,
} from '@/api/types'

export type TaskGroupBy = 'status' | 'node' | 'priority'
export type TaskDisplayMode = 'list' | 'board'
export type DueFilter = 'all' | 'overdue' | 'today' | 'week' | 'none' | 'range'

export interface TaskFilterState {
  statusId: string
  priority: TaskPriority | ''
  onlyUnblocked: boolean
  dueFilter: DueFilter
  showArchived: boolean
  nodeId?: UUID
  includeSubtree?: boolean
  dueFrom?: string
  dueTo?: string
}

export interface TaskGroup {
  key: string
  label: string
  colorVar: string
  count: number
  tasks: TaskResponse[]
  statusId?: UUID
  priority?: TaskPriority
  nodeId?: UUID | null
}

export const DEFAULT_TASK_FILTERS: TaskFilterState = {
  statusId: '',
  priority: '',
  onlyUnblocked: false,
  dueFilter: 'all',
  showArchived: false,
}

export const PRIORITY_ORDER: TaskPriority[] = ['urgent', 'high', 'medium', 'low', 'none']

export const PRIORITY_META: Record<
  TaskPriority,
  { label: string; shortLabel: string; colorVar: string }
> = {
  urgent: { label: '紧急', shortLabel: '紧急', colorVar: 'var(--wb-error)' },
  high: { label: '高优先级', shortLabel: '高优', colorVar: 'var(--wb-error)' },
  medium: { label: '中优先级', shortLabel: '中优', colorVar: 'var(--status-yellow)' },
  low: { label: '低优先级', shortLabel: '低优', colorVar: 'var(--text-muted)' },
  none: { label: '无优先级', shortLabel: '—', colorVar: 'var(--text-muted)' },
}

export const STATUS_CATEGORY_LIST_ORDER: WorkflowStatusCategory[] = [
  'review',
  'in_progress',
  'todo',
  'backlog',
  'done',
  'canceled',
]

export const STATUS_CATEGORY_BOARD_ORDER: WorkflowStatusCategory[] = [
  'backlog',
  'todo',
  'in_progress',
  'review',
  'done',
  'canceled',
]

export function statusCategoryColorVar(category: WorkflowStatusCategory | undefined): string {
  switch (category) {
    case 'in_progress':
      return 'var(--status-blue)'
    case 'review':
      return 'var(--status-yellow)'
    case 'done':
      return 'var(--status-green)'
    case 'backlog':
    case 'todo':
    case 'canceled':
    default:
      return 'var(--status-gray)'
  }
}

export function graphColorVar(colorKey: GraphColorKey | undefined): string {
  switch (colorKey) {
    case 'blue':
      return 'var(--status-blue)'
    case 'yellow':
      return 'var(--status-yellow)'
    case 'green':
      return 'var(--status-green)'
    case 'purple':
      return 'var(--status-purple)'
    case 'gray':
    default:
      return 'var(--status-gray)'
  }
}

export function isTaskUnblocked(task: Pick<TaskResponse, 'isBlocked'>): boolean {
  return !task.isBlocked
}

function toLocalDateKey(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

function addDays(date: Date, days: number): Date {
  const next = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  next.setDate(next.getDate() + days)
  return next
}

export function matchesDueFilter(dueDate: string | null, filter: DueFilter, now: Date = new Date()): boolean {
  if (filter === 'all') return true
  if (filter === 'none') return !dueDate
  if (!dueDate) return false

  const todayKey = toLocalDateKey(now)
  if (filter === 'overdue') return dueDate < todayKey
  if (filter === 'today') return dueDate === todayKey
  if (filter === 'week') {
    const weekEndKey = toLocalDateKey(addDays(now, 7))
    return dueDate >= todayKey && dueDate <= weekEndKey
  }
  return true
}

export function filterTasks(
  tasks: TaskResponse[],
  filters: TaskFilterState,
  now: Date = new Date(),
  nodeParents: ReadonlyMap<UUID, UUID | null> = new Map(),
): TaskResponse[] {
  const scope = new Set<UUID>()
  if (filters.nodeId) {
    scope.add(filters.nodeId)
    if (filters.includeSubtree) {
      const children = new Map<UUID, UUID[]>()
      for (const [id, parent] of nodeParents) {
        if (!parent) continue
        const siblings = children.get(parent)
        if (siblings) siblings.push(id)
        else children.set(parent, [id])
      }
      for (const id of scope) for (const child of children.get(id) ?? []) scope.add(child)
    }
  }
  return tasks.filter((task) => {
    if (task.parentTaskId) return false
    if (filters.nodeId && (!task.nodeId || !scope.has(task.nodeId))) return false
    if (!filters.showArchived && task.archivedAt) return false
    if (filters.statusId && task.statusId !== filters.statusId) return false
    if (filters.priority && task.priority !== filters.priority) return false
    if (filters.onlyUnblocked && !isTaskUnblocked(task)) return false
    if (filters.dueFilter === 'range') {
      if (!task.dueDate || (filters.dueFrom && task.dueDate < filters.dueFrom) ||
        (filters.dueTo && task.dueDate > filters.dueTo)) return false
    } else if (!matchesDueFilter(task.dueDate, filters.dueFilter, now)) return false
    return true
  })
}

export function sortStatusesForDisplay(
  statuses: WorkflowStatusResponse[],
  mode: 'list' | 'board' = 'list',
): WorkflowStatusResponse[] {
  const order = mode === 'board' ? STATUS_CATEGORY_BOARD_ORDER : STATUS_CATEGORY_LIST_ORDER
  return [...statuses].sort((a, b) => {
    const ai = order.indexOf(a.category)
    const bi = order.indexOf(b.category)
    if (ai !== bi) return (ai === -1 ? 99 : ai) - (bi === -1 ? 99 : bi)
    return a.sort - b.sort
  })
}

export function groupTasks(
  tasks: TaskResponse[],
  groupBy: TaskGroupBy,
  statuses: WorkflowStatusResponse[],
  nodeColorMap: ReadonlyMap<UUID, GraphColorKey> = new Map(),
  nodeNameMap: ReadonlyMap<UUID, string> = new Map(),
  includeEmptyStatusGroups = false,
  displayMode: TaskDisplayMode = 'list',
): TaskGroup[] {
  if (groupBy === 'status') {
    const orderedStatuses = sortStatusesForDisplay(statuses, displayMode)
    const buckets = new Map<UUID, TaskResponse[]>()
    for (const status of orderedStatuses) {
      buckets.set(status.id, [])
    }
    for (const task of tasks) {
      const list = buckets.get(task.statusId)
      if (list) list.push(task)
      else buckets.set(task.statusId, [task])
    }
    const groups: TaskGroup[] = []
    for (const status of orderedStatuses) {
      const list = buckets.get(status.id) ?? []
      if (!includeEmptyStatusGroups && list.length === 0) continue
      groups.push({
        key: status.id,
        label: status.name,
        colorVar: statusCategoryColorVar(status.category),
        count: list.length,
        tasks: list,
        statusId: status.id,
      })
    }
    return groups
  }

  if (groupBy === 'priority') {
    const buckets = new Map<TaskPriority, TaskResponse[]>()
    for (const priority of PRIORITY_ORDER) {
      buckets.set(priority, [])
    }
    for (const task of tasks) {
      buckets.get(task.priority)?.push(task)
    }
    return PRIORITY_ORDER
      .map((priority) => {
        const list = buckets.get(priority) ?? []
        return {
          key: priority,
          label: PRIORITY_META[priority].label,
          colorVar: PRIORITY_META[priority].colorVar,
          count: list.length,
          tasks: list,
          priority,
        }
      })
      .filter((group) => group.count > 0)
  }

  // groupBy === 'node'
  const buckets = new Map<string, { nodeId: UUID | null; label: string; tasks: TaskResponse[] }>()
  for (const task of tasks) {
    const key = task.nodeId ?? '__unassigned__'
    let entry = buckets.get(key)
    if (!entry) {
      const label = task.nodeId
        ? (nodeNameMap.get(task.nodeId) ?? task.nodeName ?? '未命名板块')
        : '收件箱'
      entry = { nodeId: task.nodeId, label, tasks: [] }
      buckets.set(key, entry)
    }
    entry.tasks.push(task)
  }

  return Array.from(buckets.entries())
    .sort(([, a], [, b]) => {
      if (!a.nodeId && b.nodeId) return 1
      if (a.nodeId && !b.nodeId) return -1
      return a.label.localeCompare(b.label, 'zh-CN')
    })
    .map(([key, entry]) => ({
      key,
      label: entry.label,
      colorVar: entry.nodeId ? graphColorVar(nodeColorMap.get(entry.nodeId)) : 'var(--status-gray)',
      count: entry.tasks.length,
      tasks: entry.tasks,
      nodeId: entry.nodeId,
    }))
}

export function formatDueDate(
  dueDate: string | null,
  now: Date = new Date(),
): { label: string; isOverdue: boolean; isToday: boolean } {
  if (!dueDate) return { label: '—', isOverdue: false, isToday: false }
  const todayKey = toLocalDateKey(now)
  const tomorrowKey = toLocalDateKey(addDays(now, 1))
  const yesterdayKey = toLocalDateKey(addDays(now, -1))

  if (dueDate === todayKey) return { label: '今天', isOverdue: false, isToday: true }
  if (dueDate === tomorrowKey) return { label: '明天', isOverdue: false, isToday: false }
  if (dueDate === yesterdayKey) return { label: '昨天', isOverdue: true, isToday: false }

  const parts = dueDate.split('-').map(Number)
  if (parts.length === 3 && !parts.some(Number.isNaN)) {
    const [y, m, d] = parts
    const label = y === now.getFullYear() ? `${m}月${d}日` : `${y}/${m}/${d}`
    return { label, isOverdue: dueDate < todayKey, isToday: false }
  }
  return { label: dueDate, isOverdue: dueDate < todayKey, isToday: false }
}

export function parseSavedViewConfig(view: SavedViewResponse): {
  filters: TaskFilterState
  groupBy: TaskGroupBy
  displayMode: TaskDisplayMode
} {
  const fc = view.filterConfig ?? {}
  const dc = view.displayConfig ?? {}
  const priority =
    typeof fc.priority === 'string' && PRIORITY_ORDER.includes(fc.priority as TaskPriority)
      ? (fc.priority as TaskPriority)
      : ''
  const dueFilter: DueFilter =
    fc.dueFilter === 'overdue' || fc.dueFilter === 'today' || fc.dueFilter === 'week' || fc.dueFilter === 'none' || fc.dueFilter === 'range'
      ? fc.dueFilter
      : 'all'
  const groupBy: TaskGroupBy =
    dc.groupBy === 'node' || dc.groupBy === 'priority' || dc.groupBy === 'status'
      ? dc.groupBy
      : 'status'

  return {
    filters: {
      statusId: typeof fc.statusId === 'string' ? fc.statusId : '',
      priority,
      onlyUnblocked: fc.onlyUnblocked === true,
      ...(typeof fc.nodeId === 'string' && fc.nodeId.trim() ? { nodeId: fc.nodeId, includeSubtree: fc.includeSubtree === true } : {}),
      ...(dueFilter === 'range' && typeof fc.dueFrom === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(fc.dueFrom) ? { dueFrom: fc.dueFrom } : {}),
      ...(dueFilter === 'range' && typeof fc.dueTo === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(fc.dueTo) ? { dueTo: fc.dueTo } : {}),
      dueFilter,
      showArchived: fc.showArchived === true,
    },
    groupBy,
    displayMode: dc.mode === 'board' ? 'board' : 'list',
  }
}

export function buildSavedViewConfig(
  filters: TaskFilterState,
  groupBy: TaskGroupBy,
  displayMode?: TaskDisplayMode,
): { filterConfig: Record<string, unknown>; displayConfig: Record<string, unknown> } {
  const filterConfig: Record<string, unknown> = {}
  if (filters.nodeId) {
    filterConfig.nodeId = filters.nodeId
    if (filters.includeSubtree) filterConfig.includeSubtree = true
  }
  if (filters.dueFilter === 'range') {
    if (filters.dueFrom) filterConfig.dueFrom = filters.dueFrom
    if (filters.dueTo) filterConfig.dueTo = filters.dueTo
  }
  if (filters.statusId) filterConfig.statusId = filters.statusId
  if (filters.priority) filterConfig.priority = filters.priority
  if (filters.onlyUnblocked) filterConfig.onlyUnblocked = true
  if (filters.dueFilter !== 'all') filterConfig.dueFilter = filters.dueFilter
  if (filters.showArchived) filterConfig.showArchived = true

  return {
    filterConfig,
    displayConfig: { groupBy, ...(displayMode ? { mode: displayMode } : {}) },
  }
}

export function summarizeFilterBadges(
  filters: TaskFilterState,
  statuses: WorkflowStatusResponse[],
): string[] {
  const badges: string[] = []
  if (filters.dueFilter === 'today') badges.push('今天')
  else if (filters.dueFilter === 'week') badges.push('本周')
  else if (filters.dueFilter === 'overdue') badges.push('已逾期')
  else if (filters.dueFilter === 'none') badges.push('无截止日')
  else if (filters.dueFilter === 'range') {
    badges.push([filters.dueFrom, filters.dueTo].filter(Boolean).join(' 至 ') || '有截止日')
  }

  if (filters.priority) {
    badges.push(PRIORITY_META[filters.priority].shortLabel)
  }
  if (filters.onlyUnblocked) {
    badges.push('未阻塞')
  }
  if (filters.statusId) {
    const st = statuses.find((s) => s.id === filters.statusId)
    if (st) badges.push(st.name)
  }
  if (filters.showArchived) {
    badges.push('含归档')
  }
  return badges
}
