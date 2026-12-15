export const routeLoaders = {
  welcome: () => import('@/views/WelcomeView.vue'),
  auth: () => import('@/views/AuthView.vue'),
  docs: () => import('@/views/DocsView.vue'),
  graph: () => import('@/views/GraphView.vue'),
  'my-tasks': () => import('@/views/MyTasksView.vue'),
  activity: () => import('@/views/ActivityTrashView.vue'),
  dashboard: () => import('@/views/DashboardView.vue'),
  planning: () => import('@/views/PlanningView.vue'),
  node: () => import('@/views/NodeWorkspaceView.vue'),
  'saved-view': () => import('@/views/SavedViewPage.vue'),
  trash: () => import('@/views/TrashView.vue'),
  settings: () => import('@/views/SettingsView.vue'),
  'graph-benchmark': () => import('@/views/GraphBenchmarkView.vue'),
} as const

export type PrefetchableRouteName = keyof typeof routeLoaders

const LIGHTWEIGHT_WORKBENCH_PREFETCHERS: Array<() => Promise<unknown>> = [
  routeLoaders['my-tasks'],
  routeLoaders.planning,
  routeLoaders.node,
  routeLoaders.dashboard,
  routeLoaders['saved-view'],
  routeLoaders.activity,
  routeLoaders.trash,
  routeLoaders.settings,
  () => import('@/modules/tasks/TaskDetailDrawer.vue'),
]

const prefetchedNames = new Set<string>()
let idlePrefetchScheduled = false

export function prefetchRouteByName(name: string) {
  if (prefetchedNames.has(name)) return
  const loader = routeLoaders[name as PrefetchableRouteName]
  if (!loader) return
  prefetchedNames.add(name)
  void loader().catch(() => {
    prefetchedNames.delete(name)
  })
}

/**
 * Prefetches lightweight workbench view chunks during browser idle time after unlock.
 * Intentionally excludes GraphView (@antv/g6 ~1.38 MB), which is only loaded when
 * visiting the graph route or hovering its sidebar navigation item.
 */
export function scheduleWorkbenchIdlePrefetch() {
  if (idlePrefetchScheduled || typeof window === 'undefined') return
  idlePrefetchScheduled = true

  const run = () => {
    for (const load of LIGHTWEIGHT_WORKBENCH_PREFETCHERS) {
      void load().catch(() => {
        // Ignore transient prefetch errors; Vue Router will retry on navigation.
      })
    }
  }

  const ric = (window as Window & {
    requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => number
  }).requestIdleCallback

  if (typeof ric === 'function') {
    ric(run, { timeout: 2500 })
  } else {
    window.setTimeout(run, 600)
  }
}
