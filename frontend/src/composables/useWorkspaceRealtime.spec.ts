// @vitest-environment jsdom
import { createApp, defineComponent, nextTick, ref } from 'vue'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  resourcesForEntityType,
  useWorkspaceRealtime,
  type RealtimeEventSource,
} from './useWorkspaceRealtime'

class FakeEventSource implements RealtimeEventSource {
  readonly url: string
  closed = false
  onerror: ((event: Event) => void) | null = null
  private listeners = new Map<string, Array<(event: MessageEvent) => void>>()

  constructor(url: string) {
    this.url = url
  }

  addEventListener(type: string, listener: (event: MessageEvent) => void) {
    const list = this.listeners.get(type) ?? []
    list.push(listener)
    this.listeners.set(type, list)
  }

  emit(type: string, data: unknown) {
    const event = { data: typeof data === 'string' ? data : JSON.stringify(data) } as MessageEvent
    for (const listener of this.listeners.get(type) ?? []) {
      listener(event)
    }
  }

  triggerError() {
    this.onerror?.(new Event('error'))
  }

  close() {
    this.closed = true
  }
}

describe('useWorkspaceRealtime', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('maps entity types to precision query resource keys', () => {
    expect(resourcesForEntityType('task')).toContain('tasks')
    expect(resourcesForEntityType('task')).toContain('graph')
    expect(resourcesForEntityType('knowledge_node')).toContain('tree')
    expect(resourcesForEntityType('knowledge_link')).toContain('backlinks')
    expect(resourcesForEntityType('saved_view')).toEqual(['views'])
    expect(resourcesForEntityType('workflow_status')).toEqual(['statuses', 'graph', 'planning'])
    expect(resourcesForEntityType('task_template')).toEqual(['templates'])
    expect(resourcesForEntityType('external_resource')).toEqual(['resources'])
    expect(resourcesForEntityType('learning_cycle')).toEqual(['planning', 'activities'])
    expect(resourcesForEntityType('learning_milestone')).toEqual(['planning', 'activities'])
    expect(resourcesForEntityType('review_record')).toEqual(['reviews', 'activities'])
  })

  it('invalidates targeted queries on workspace_changed and shows auto-fading MCP badge', async () => {
    const queryClient = new QueryClient()
    const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue()
    const sources: FakeEventSource[] = []

    const wsId = ref<string | null>('ws-1')
    const enabled = ref(true)
    let api!: ReturnType<typeof useWorkspaceRealtime>

    const Host = defineComponent({
      setup() {
        api = useWorkspaceRealtime(wsId, {
          enabled,
          mcpBadgeDurationMs: 4000,
          eventSourceFactory: (url) => {
            const es = new FakeEventSource(url)
            sources.push(es)
            return es
          },
        })
        return () => null
      },
    })

    const container = document.createElement('div')
    const app = createApp(Host)
    app.use(VueQueryPlugin, { queryClient })
    app.mount(container)

    expect(sources).toHaveLength(1)
    expect(sources[0].url).toBe('/api/v1/workspaces/ws-1/events')

    sources[0].emit('connected', { workspaceId: 'ws-1' })
    expect(api.connected.value).toBe(true)
    expect(invalidateSpy).not.toHaveBeenCalled()

    sources[0].emit('workspace_changed', {
      workspaceId: 'ws-1',
      entityType: 'saved_view',
      entityId: 'v-1',
      action: 'saved_view.created',
      source: 'rest',
      occurredAt: new Date().toISOString(),
    })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'views'] })
    expect(api.mcpSyncVisible.value).toBe(false)

    sources[0].emit('workspace_changed', {
      workspaceId: 'ws-1',
      entityType: 'knowledge_node',
      entityId: 'n-1',
      action: 'knowledge_node.archived',
      source: 'mcp',
      occurredAt: new Date().toISOString(),
    })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'tree'] })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-1', 'graph'] })
    expect(api.mcpSyncVisible.value).toBe(true)

    vi.advanceTimersByTime(4000)
    expect(api.mcpSyncVisible.value).toBe(false)

    // Switching workspace closes old source and opens new one
    wsId.value = 'ws-2'
    await nextTick()
    expect(sources[0].closed).toBe(true)
    expect(sources).toHaveLength(2)
    expect(sources[1].url).toBe('/api/v1/workspaces/ws-2/events')

    // Locking session closes active source
    enabled.value = false
    await nextTick()
    expect(sources[1].closed).toBe(true)

    app.unmount()
  })

  it('reconnects with exponential backoff and resyncs core queries after reconnect', async () => {
    const queryClient = new QueryClient()
    const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue()
    const sources: FakeEventSource[] = []

    const Host = defineComponent({
      setup() {
        useWorkspaceRealtime('ws-reconnect', {
          eventSourceFactory: (url) => {
            const es = new FakeEventSource(url)
            sources.push(es)
            return es
          },
        })
        return () => null
      },
    })

    const container = document.createElement('div')
    const app = createApp(Host)
    app.use(VueQueryPlugin, { queryClient })
    app.mount(container)

    expect(sources).toHaveLength(1)
    sources[0].emit('connected', { workspaceId: 'ws-reconnect' })

    // First disconnect -> 1s backoff
    sources[0].triggerError()
    expect(sources[0].closed).toBe(true)
    vi.advanceTimersByTime(999)
    expect(sources).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(sources).toHaveLength(2)

    // Second disconnect -> 2s backoff
    sources[1].triggerError()
    vi.advanceTimersByTime(1999)
    expect(sources).toHaveLength(2)
    vi.advanceTimersByTime(1)
    expect(sources).toHaveLength(3)

    // Reconnect succeeds -> triggers full core query resync
    sources[2].emit('connected', { workspaceId: 'ws-reconnect' })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-reconnect', 'tree'] })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-reconnect', 'graph'] })
    expect(invalidateSpy).toHaveBeenCalledWith({ queryKey: ['workspaces', 'ws-reconnect', 'tasks'] })

    app.unmount()
    expect(sources[2].closed).toBe(true)
  })
})
