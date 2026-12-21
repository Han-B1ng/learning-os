import { onUnmounted, ref, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import type { UUID } from '@/api/types'

export interface WorkspaceChangedEventMessage {
  workspaceId: UUID
  entityType: string
  entityId: UUID | null
  action: string
  source: string
  occurredAt: string
}

export interface RealtimeEventSource {
  addEventListener(type: string, listener: (event: MessageEvent) => void): void
  close(): void
  onerror: ((event: Event) => void) | null
}

export interface UseWorkspaceRealtimeOptions {
  enabled?: MaybeRefOrGetter<boolean>
  mcpBadgeDurationMs?: number
  eventSourceFactory?: (url: string) => RealtimeEventSource
}

const BACKOFF_DELAYS_MS = [1_000, 2_000, 5_000, 15_000] as const

const ALL_CORE_RESOURCES = [
  'tree',
  'graph',
  'local-graph',
  'tasks',
  'task-detail',
  'inbox',
  'views',
  'statuses',
  'templates',
  'resources',
  'activities',
  'backlinks',
  'node-links',
  'trash',
  'planning',
  'reviews',
] as const

export function resourcesForEntityType(entityType: string): readonly string[] {
  switch (entityType) {
    case 'workspace_membership':
      return ['members', 'tasks', 'task-detail']
    case 'task':
      return ['tasks', 'task-detail', 'inbox', 'graph', 'local-graph', 'activities', 'backlinks', 'trash', 'planning']
    case 'knowledge_node':
    case 'knowledge_link':
      return ['tree', 'graph', 'local-graph', 'backlinks', 'node-links', 'tasks', 'activities', 'trash']
    case 'saved_view':
      return ['views']
    case 'workflow_status':
      return ['statuses', 'graph', 'planning']
    case 'task_template':
      return ['templates']
    case 'external_resource':
      return ['resources']
    case 'learning_cycle':
    case 'learning_milestone':
      return ['planning', 'activities']
    case 'review_record':
      return ['reviews', 'activities']
    default:
      return ['tree', 'graph', 'tasks', 'inbox', 'activities', 'planning', 'reviews']
  }
}

function defaultEventSourceFactory(url: string): RealtimeEventSource {
  return new EventSource(url, { withCredentials: true }) as unknown as RealtimeEventSource
}

export function useWorkspaceRealtime(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  options: UseWorkspaceRealtimeOptions = {},
) {
  const queryClient = useQueryClient()
  const connected = ref(false)
  const mcpSyncVisible = ref(false)

  const mcpBadgeDurationMs = options.mcpBadgeDurationMs ?? 4_000
  const createEventSource = options.eventSourceFactory ?? defaultEventSourceFactory

  let activeSource: RealtimeEventSource | null = null
  let reconnectTimer: ReturnType<typeof setTimeout> | null = null
  let mcpBadgeTimer: ReturnType<typeof setTimeout> | null = null
  let reconnectAttempt = 0
  let needsResyncOnReconnect = false
  let disposed = false

  function clearReconnectTimer() {
    if (reconnectTimer !== null) {
      clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  function clearMcpBadgeTimer() {
    if (mcpBadgeTimer !== null) {
      clearTimeout(mcpBadgeTimer)
      mcpBadgeTimer = null
    }
  }

  function closeCurrent() {
    clearReconnectTimer()
    if (activeSource) {
      activeSource.onerror = null
      activeSource.close()
      activeSource = null
    }
    connected.value = false
  }

  function invalidateResources(wsId: UUID, resources: readonly string[]) {
    for (const resource of resources) {
      void queryClient.invalidateQueries({ queryKey: ['workspaces', wsId, resource] })
    }
  }

  function showMcpSyncBadge() {
    mcpSyncVisible.value = true
    clearMcpBadgeTimer()
    mcpBadgeTimer = setTimeout(() => {
      mcpSyncVisible.value = false
      mcpBadgeTimer = null
    }, mcpBadgeDurationMs)
  }

  function connect(wsId: UUID) {
    closeCurrent()
    if (disposed || typeof EventSource === 'undefined' && !options.eventSourceFactory) {
      return
    }

    const url = `/api/v1/workspaces/${encodeURIComponent(wsId)}/events`
    const source = createEventSource(url)
    activeSource = source

    source.addEventListener('connected', () => {
      if (activeSource !== source) return
      connected.value = true
      reconnectAttempt = 0
      if (needsResyncOnReconnect) {
        needsResyncOnReconnect = false
        invalidateResources(wsId, ALL_CORE_RESOURCES)
      }
    })

    source.addEventListener('workspace_changed', (event: MessageEvent) => {
      if (activeSource !== source) return
      try {
        const payload = JSON.parse(String(event.data)) as Partial<WorkspaceChangedEventMessage>
        const targetWs = payload.workspaceId ?? wsId
        if (targetWs !== wsId) return
        if (payload.entityType === 'workspace_membership' || payload.entityType === 'workspace') {
          void queryClient.invalidateQueries({ queryKey: ['workspaces'], exact: true })
          void queryClient.invalidateQueries({ queryKey: ['teams'] })
        }
        invalidateResources(wsId, resourcesForEntityType(payload.entityType ?? ''))
        if (payload.source === 'mcp') {
          showMcpSyncBadge()
        }
      } catch {
        invalidateResources(wsId, ['tree', 'graph', 'tasks', 'inbox', 'activities'])
      }
    })

    source.onerror = () => {
      if (activeSource !== source) return
      connected.value = false
      source.onerror = null
      source.close()
      activeSource = null
      needsResyncOnReconnect = true
      void queryClient.invalidateQueries({ queryKey: ['workspaces'], exact: true })

      if (disposed) return
      const delay = BACKOFF_DELAYS_MS[Math.min(reconnectAttempt, BACKOFF_DELAYS_MS.length - 1)]
      reconnectAttempt += 1
      clearReconnectTimer()
      reconnectTimer = setTimeout(() => {
        reconnectTimer = null
        const currentWsId = toValue(workspaceId)
        const isEnabled = options.enabled === undefined ? true : Boolean(toValue(options.enabled))
        if (!disposed && isEnabled && currentWsId === wsId) {
          connect(wsId)
        }
      }, delay)
    }
  }

  watch(
    [() => toValue(workspaceId) ?? null, () => (options.enabled === undefined ? true : Boolean(toValue(options.enabled)))],
    ([wsId, isEnabled]) => {
      reconnectAttempt = 0
      needsResyncOnReconnect = false
      if (wsId && isEnabled) {
        connect(wsId)
      } else {
        closeCurrent()
      }
    },
    { immediate: true },
  )

  onUnmounted(() => {
    disposed = true
    closeCurrent()
    clearMcpBadgeTimer()
  })

  return {
    connected,
    mcpSyncVisible,
  }
}
