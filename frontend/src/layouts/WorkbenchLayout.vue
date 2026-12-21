<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { computed, onMounted, onUnmounted, provide, ref, watch } from 'vue'
import { Box, CalendarRange, ChevronDown, ChevronRight, Copy, Inbox, Layers, Link2, Network, PanelLeft, Plus, Search, SquarePen } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import type { KnowledgeSearchHit } from '@/api/types'
import {
  prefetchRouteData,
  useInboxQuery,
  useKnowledgeTreeQuery,
  useTaskDetailQuery,
  useViewsQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import { useHotkeys } from '@/composables/useHotkeys'
import { useWorkspaceRealtime } from '@/composables/useWorkspaceRealtime'
import SidebarAccountFooter from '@/modules/auth/SidebarAccountFooter.vue'
import QuickCapture from '@/modules/inbox/QuickCapture.vue'
import KnowledgeTreePanel from '@/modules/tree/KnowledgeTreePanel.vue'
import { flattenKnowledgeTree, type FlatTreeOption } from '@/modules/tree/treeUtils'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import CreateSavedView from '@/modules/workbench/CreateSavedView.vue'
import { iconCatalog, iconColorValue, parseIcon } from '@/modules/workbench/iconCatalog'
import CommandPalette from '@/modules/workbench/CommandPalette.vue'
import { openWorkspaceCreateKey, personalNavigation, themeOptions, workspaceNavigation } from '@/modules/workbench/navigation'
import WorkspaceSwitcher from '@/modules/workspace/WorkspaceSwitcher.vue'
import { prefetchRouteByName } from '@/router/routeLoaders'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { clampSidebar, useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()
const ownerSession = useOwnerSessionStore()
const queryClient = useQueryClient()
const route = useRoute()
const router = useRouter()

function prefetchNav(routeName: string) {
  prefetchRouteByName(routeName)
  prefetchRouteData(queryClient, routeName, workspaceId.value)
}
const theme = themeOptions
const workspaces = useWorkspacesQuery()
const workspaceList = computed(() => workspaces.data.value ?? [])
const activeWorkspace = computed(() => workspaceList.value.find((space) => space.id === store.activeWorkspaceId) ?? null)
const readOnly = computed(() => activeWorkspace.value?.myRole === 'viewer')
const workspaceId = computed(() => activeWorkspace.value?.id ?? null)
const { mcpSyncVisible } = useWorkspaceRealtime(workspaceId, {
  enabled: computed(() => ownerSession.phase === 'unlocked'),
})
const tree = useKnowledgeTreeQuery(workspaceId)
const inbox = useInboxQuery(workspaceId)
const views = useViewsQuery(workspaceId)
const flatNodes = computed(() => flattenKnowledgeTree(tree.data.value ?? []))
const savedViews = computed(() => views.data.value ?? [])
const count = computed(() => inbox.data.value?.length ?? 0)
const switcher = ref<InstanceType<typeof WorkspaceSwitcher> | null>(null)
provide(openWorkspaceCreateKey, () => switcher.value?.openCreate())
const createViewOpen = ref(false)
const treePanel = ref<InstanceType<typeof KnowledgeTreePanel> | null>(null)
const workspaceOpen = ref(true)
const viewsOpen = ref(true)
const overlay = ref<'commands' | 'capture' | null>(null)
const narrow = ref(false)
const sidebarOverlay = computed(() => narrow.value && !store.sidebarCollapsed)
let mobileViewport: MediaQueryList | undefined

function updateViewport() {
  narrow.value = mobileViewport?.matches ?? false
  if (narrow.value) store.setSidebarOpen(false, false)
}

function closeSidebar() {
  store.setSidebarOpen(false, false)
}
const captureNodeId = ref<string>()
const benchmark = computed(() => route.name === 'graph-benchmark')
const navigation = [...personalNavigation, ...Object.values(workspaceNavigation)]
const title = computed(() => {
  if (route.name === 'node') return flatNodes.value.find((row) => row.id === route.params.nodeId)?.pathLabel ?? '知识板块'
  if (route.name === 'saved-view') return savedViews.value.find(view => view.id === route.params.viewId)?.name ?? '视图'
  if (typeof route.meta.title === 'string') return route.meta.title
  if (benchmark.value) return '图谱压测'
  return navigation.find((item) => item.name === route.name)?.label ?? 'Learning OS'
})
const breadcrumbs = computed(() => {
  if (route.name !== 'node') return []
  const nodes = new Map(flatNodes.value.map((node) => [node.id, node]))
  const path: FlatTreeOption[] = []
  let row = nodes.get(String(route.params.nodeId))
  while (row && !path.some((item) => item.id === row?.id)) {
    path.unshift(row)
    row = row.node.parentId ? nodes.get(row.node.parentId) : undefined
  }
  return path
})

const supportedTaskView = computed(() => ['my-tasks', 'dashboard', 'saved-view', 'node', 'planning'].includes(String(route.name)))
const routeTaskId = useTaskPanel()
const shellTaskId = computed(() => supportedTaskView.value ? routeTaskId.value : null)
const taskDetailQuery = useTaskDetailQuery(workspaceId, shellTaskId)
const task = computed(() => taskDetailQuery.data.value)
const taskNode = computed(() => flatNodes.value.find(node => node.id === task.value?.nodeId))
const taskNodeIcon = computed(() => parseIcon(taskNode.value?.node.icon, 'box'))
const returnQuery = computed(() => {
  const query = { ...route.query }
  delete query.task
  return query
})
const backToView = computed(() => ({ path: route.path, query: returnQuery.value, hash: route.hash, replace: true }))

function handleSettingsKey(event: KeyboardEvent) {
  if (event.defaultPrevented || event.repeat || event.isComposing || event.altKey || event.shiftKey ||
    !(event.metaKey || event.ctrlKey) || event.key !== ',') return
  event.preventDefault()
  overlay.value = null
  void router.push('/settings')
}
onMounted(() => {
  mobileViewport = window.matchMedia('(width < 768px)')
  updateViewport()
  mobileViewport.addEventListener('change', updateViewport)
  window.addEventListener('keydown', handleSettingsKey)
})
onUnmounted(() => {
  window.removeEventListener('keydown', handleSettingsKey)
  mobileViewport?.removeEventListener('change', updateViewport)
})

async function copyTask(kind: 'id' | 'link') {
  if (!task.value) return
  try {
    await navigator.clipboard.writeText(kind === 'id' ? task.value.identifier : window.location.href)
    store.pushToast(kind === 'id' ? '已复制任务编号' : '已复制任务链接', 'success')
  } catch {
    store.pushToast('无法访问剪贴板', 'error')
  }
}

function resizeSidebar(event: PointerEvent) {
  if (event.button !== 0 || !(event.currentTarget instanceof HTMLElement)) return
  const handle = event.currentTarget
  handle.setPointerCapture(event.pointerId)
  const start = event.clientX
  const width = store.sidebarWidth
  const move = (e: PointerEvent) => { store.sidebarWidth = clampSidebar(width + e.clientX - start) }
  handle.addEventListener('pointermove', move)
  handle.addEventListener('lostpointercapture', () => {
    handle.removeEventListener('pointermove', move)
    store.setSidebarWidth(store.sidebarWidth)
  }, { once: true })
}

watch(workspaceList, (list) => {
  if (!workspaces.isSuccess.value) return
  if (!list.some((space) => space.id === store.activeWorkspaceId)) {
    store.setActiveWorkspaceId(list[0]?.id ?? null)
  }
}, { immediate: true })

watch(() => route.fullPath, () => {
  if (sidebarOverlay.value) closeSidebar()
})

function switchWorkspace(id: string) {
  if (store.activeWorkspaceId === id) return
  overlay.value = null
  createViewOpen.value = false
  store.setActiveWorkspaceId(id)
  if (route.name === 'node' || route.name === 'saved-view') void router.push(store.defaultHome)
  else if (shellTaskId.value) routeTaskId.value = null
}

function openSearchHit(hit: KnowledgeSearchHit) {
  const query = hit.taskId ? { task: hit.taskId } : {}
  if (hit.nodeId) void router.push({ name: 'node', params: { nodeId: hit.nodeId }, query })
  else if (hit.taskId) void router.push({ name: 'my-tasks', query })
}

function openCapture() {
  if (readOnly.value || !workspaceId.value) return false
  captureNodeId.value = route.name === 'node' && flatNodes.value.some((row) => row.id === route.params.nodeId)
    ? String(route.params.nodeId)
    : undefined
  overlay.value = 'capture'
  return true
}

const commands = computed(() => [
  ...(workspaceId.value && !readOnly.value ? [
    { id: 'create-task', label: '新建任务', hint: 'C', run: openCapture },
    { id: 'create-view', label: '新建自定义视图', run: () => { viewsOpen.value = true; createViewOpen.value = true } },
    { id: 'create-node', label: '新建知识板块', run: () => treePanel.value?.openCreate() },
  ] : []),
  { id: 'shortcuts', label: '任务快捷键 · S 状态 / P 优先级 / M 归板块 / H 暂缓', hint: '?', run: () => { void router.push('/settings/about') } },
  ...navigation.map((item) => ({
    id: item.name, label: item.label, hint: '跳转',
    run: () => { void router.push(item.to) },
  })),
  ...theme.map((item) => ({
    id: item.value, label: `切换外观 · ${item.label}`, run: () => store.setTheme(item.value),
  })),
  ...savedViews.value.map((view) => ({
    id: `view-${view.id}`, label: view.name, hint: '已保存视图',
    run: () => { void router.push({ name: 'saved-view', params: { viewId: view.id } }) },
  })),
  ...flatNodes.value.map((row) => ({
    id: `node-${row.id}`, label: row.name, hint: row.pathLabel,
    run: () => { void router.push({ name: 'node', params: { nodeId: row.id } }) },
  })),
])

useHotkeys({
  sidebar: () => store.toggleSidebar(),
  capture: openCapture,
  commands: () => { overlay.value = 'commands' },
})
</script>

<template>
  <div class="workbench" :class="{ 'sidebar-collapsed': store.sidebarCollapsed, 'los-shell-task-active': task }" :style="{ '--los-sidebar-width': store.sidebarWidth + 'px' }">
    <aside class="wb-sidebar" :inert="store.sidebarCollapsed" aria-label="工作台侧栏">
      <div class="wb-sidebar-header">
        <WorkspaceSwitcher ref="switcher" :workspaces="workspaceList" :active-workspace="activeWorkspace" @switch="switchWorkspace" />
        <button class="wb-icon" type="button" aria-label="搜索命令" aria-keyshortcuts="Meta+K Control+K" title="搜索命令（⌘K / Ctrl+K）" @click="overlay = 'commands'">
          <Search class="size-4" />
        </button>
        <button class="wb-icon wb-outlined" type="button" aria-label="快速新建" aria-keyshortcuts="C" title="快速新建（C）" :disabled="!workspaceId || readOnly" @click="openCapture">
          <SquarePen class="size-4" />
        </button>
      </div>

      <nav class="wb-sidebar-navigation" aria-label="工作台导航">
        <RouterLink
          v-for="item in personalNavigation"
          :key="item.name"
          class="wb-row"
          :to="item.to"
          @mouseenter="prefetchNav(item.name)"
          @focus="prefetchNav(item.name)"
        >
          <component :is="item.icon" class="size-4 shrink-0" />
          {{ item.label }}
          <span v-if="item.name === 'inbox' && inbox.data.value" class="ml-auto font-mono text-[11px] text-[var(--text-muted)]">{{ count }}</span>
        </RouterLink>

        <section class="wb-nav-section" aria-label="工作空间">
          <button type="button" class="wb-section-label" :aria-expanded="workspaceOpen" @click="workspaceOpen = !workspaceOpen">
            工作空间 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !workspaceOpen }" />
          </button>
          <template v-if="workspaceOpen">
            <RouterLink
              class="wb-row"
              :to="workspaceNavigation.dashboard.to"
              @mouseenter="prefetchNav('dashboard')"
              @focus="prefetchNav('dashboard')"
            >
              <component :is="workspaceNavigation.dashboard.icon" class="size-4" /> 仪表盘
            </RouterLink>
            <RouterLink
              class="wb-row"
              :to="workspaceNavigation.planning.to"
              @mouseenter="prefetchNav('planning')"
              @focus="prefetchNav('planning')"
            >
              <component :is="workspaceNavigation.planning.icon" class="size-4" /> 规划与复习
            </RouterLink>
            <div class="flex items-center justify-between">
              <button class="wb-row min-w-0 flex-1" type="button" :aria-expanded="viewsOpen" @click="viewsOpen = !viewsOpen">
                <Layers class="size-4" /> 视图 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !viewsOpen }" />
              </button>
              <button type="button" class="wb-icon" aria-label="新建自定义视图" :disabled="!workspaceId || readOnly"
                @click="viewsOpen = true; createViewOpen = true"><Plus class="size-4" /></button>
            </div>
            <ul v-if="viewsOpen && workspaceId">
              <li v-for="view in savedViews" :key="view.id">
                <RouterLink
                  class="wb-row pl-5!"
                  :to="{ name: 'saved-view', params: { viewId: view.id } }"
                  @mouseenter="prefetchNav('saved-view')"
                  @focus="prefetchNav('saved-view')"
                >
                  <component :is="iconCatalog[parseIcon(view.icon).iconKey]" class="size-4 shrink-0"
                    :style="{ color: iconColorValue(parseIcon(view.icon).colorKey) }" />
                  <span class="truncate">{{ view.name }}</span>
                </RouterLink>
              </li>
              <li v-if="views.isError.value">
                <button class="wb-button ml-5" type="button" @click="views.refetch()">重试加载视图</button>
              </li>
            </ul>
            <RouterLink
              class="wb-row"
              :to="workspaceNavigation.trash.to"
              @mouseenter="prefetchNav('trash')"
              @focus="prefetchNav('trash')"
            >
              <component :is="workspaceNavigation.trash.icon" class="size-4" /> {{ workspaceNavigation.trash.label }}
            </RouterLink>
          </template>
        </section>

        <KnowledgeTreePanel v-if="workspaceId" :key="workspaceId" ref="treePanel" :workspace-id="workspaceId" :read-only="readOnly" />
      </nav>

      <SidebarAccountFooter />

      <div v-if="!store.sidebarCollapsed" class="los-sidebar-resize" role="separator" tabindex="0"
        aria-label="调整侧栏宽度" aria-orientation="vertical" :aria-valuenow="store.sidebarWidth" :aria-valuemin="210" :aria-valuemax="340"
        @pointerdown.prevent="resizeSidebar" @keydown.left.prevent="store.setSidebarWidth(store.sidebarWidth - 10)"
        @keydown.right.prevent="store.setSidebarWidth(store.sidebarWidth + 10)" />
    </aside>

    <button v-if="sidebarOverlay" class="wb-mobile-scrim" type="button" aria-label="收起侧栏" @click="closeSidebar" />
    <div class="wb-main" :inert="sidebarOverlay">
      <header class="wb-topbar">
        <span v-if="readOnly" class="wb-badge shrink-0">只读成员（Viewer）</span>
        <button type="button" class="wb-icon" :aria-label="store.sidebarCollapsed ? '展开侧栏' : '收起侧栏'" aria-keyshortcuts="[" @click="store.toggleSidebar()">
          <PanelLeft class="size-4" />
        </button>
        <nav v-if="route.name === 'node' || shellTaskId" class="los-breadcrumb" aria-label="当前位置">
          <template v-if="route.name === 'node' && breadcrumbs.length">
            <RouterLink to="/">知识树</RouterLink>
            <template v-for="(node, index) in breadcrumbs" :key="node.id">
              <ChevronRight class="size-3 shrink-0" aria-hidden="true" />
              <RouterLink v-if="index < breadcrumbs.length - 1" class="los-breadcrumb-parent"
                :to="{ name: 'node', params: { nodeId: node.id } }" :title="node.name">
                <Box class="size-3 shrink-0" aria-hidden="true" /><span class="truncate">{{ node.name }}</span>
              </RouterLink>
              <RouterLink v-else-if="shellTaskId" :to="backToView" :title="node.name"><span class="truncate">{{ node.name }}</span></RouterLink>
              <span v-else class="truncate" aria-current="page" :title="node.name">{{ node.name }}</span>
            </template>
          </template>
          <RouterLink v-else-if="shellTaskId" :to="backToView" :title="title"><span class="truncate">{{ title }}</span></RouterLink>
          <span v-else>{{ title }}</span>
          <template v-if="shellTaskId">
            <template v-if="route.name !== 'node' && task?.nodeId">
              <ChevronRight class="size-3 shrink-0" aria-hidden="true" />
              <RouterLink class="los-breadcrumb-parent" :to="{ name: 'node', params: { nodeId: task.nodeId } }" :title="taskNode?.name ?? task.nodeName ?? undefined">
                <component :is="iconCatalog[taskNodeIcon.iconKey]" class="size-3 shrink-0" :style="{ color: iconColorValue(taskNodeIcon.colorKey) }" /><span class="truncate">{{ taskNode?.name ?? task.nodeName ?? '所属板块' }}</span>
              </RouterLink>
            </template>
            <ChevronRight class="size-3 shrink-0" aria-hidden="true" />
            <span v-if="task" class="los-breadcrumb-task" aria-current="page" :title="task.title">
              <span class="font-mono">{{ task.identifier }}</span> <span class="truncate">{{ task.title }}</span>
            </span>
            <span v-else class="truncate los-muted">{{ taskDetailQuery.isError.value ? '任务不可用' : '正在加载任务…' }}</span>
            <div v-if="task" class="flex shrink-0 items-center">
              <button type="button" class="wb-icon" aria-label="复制任务编号" title="复制任务编号" @click="copyTask('id')"><Copy class="size-3.5" /></button>
              <button type="button" class="wb-icon" aria-label="复制任务链接" title="复制任务链接" @click="copyTask('link')"><Link2 class="size-3.5" /></button>
            </div>
          </template>
        </nav>
        <span v-else class="min-w-0 flex-1 truncate font-medium">{{ title }}</span>
        <span
          v-if="mcpSyncVisible"
          class="inline-flex shrink-0 items-center gap-1.5 rounded-full border border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-2.5 py-0.5 text-[11px] font-medium text-[var(--text-secondary)]"
          role="status"
          aria-live="polite"
        >
          <span class="size-1.5 rounded-full bg-emerald-500" aria-hidden="true" />
          AI 已同步更新
        </span>
        <div v-if="store.sidebarCollapsed" class="los-small-shell-actions flex shrink-0 items-center">
          <button class="wb-icon" type="button" aria-label="搜索命令" @click="overlay = 'commands'"><Search class="size-4" /></button>
          <button class="wb-icon" type="button" aria-label="快速新建" :disabled="!workspaceId || readOnly" @click="openCapture"><SquarePen class="size-4" /></button>
        </div>
      </header>

      <main class="wb-stage">
        <RouterView v-if="benchmark || workspaceId" :key="benchmark ? 'benchmark' : workspaceId ?? ''" />
        <div v-else class="wb-empty">
          <p v-if="workspaces.isPending.value" role="status">正在加载学习空间…</p>
          <template v-else-if="workspaces.isError.value">
            <p role="alert">{{ normalizeApiError(workspaces.error.value).message }}</p>
            <button class="wb-button wb-primary" type="button" @click="workspaces.refetch()">重新连接</button>
            <RouterLink class="wb-button" to="/dev/graph-benchmark">图谱压测</RouterLink>
          </template>
          <template v-else>
            <h1 class="text-lg font-semibold">创建你的学习空间</h1>
            <button class="wb-button wb-primary" type="button" @click="switcher?.openCreate()">新建空间</button>
          </template>
        </div>
      </main>
    </div>

    <nav v-if="workspaceId && !benchmark" class="wb-mobile-nav" :inert="sidebarOverlay" aria-label="移动工作台快捷操作">
      <RouterLink :to="{ name: 'inbox' }"><Inbox aria-hidden="true" />收件箱</RouterLink>
      <button type="button" :disabled="readOnly" @click="openCapture"><Plus aria-hidden="true" />快速捕获</button>
      <button type="button" @click="overlay = 'commands'"><Search aria-hidden="true" />全局搜索</button>
      <RouterLink :to="{ name: 'planning', query: { tab: 'reviews' } }"><CalendarRange aria-hidden="true" />规划与温习</RouterLink>
      <RouterLink :to="{ name: 'graph' }"><Network aria-hidden="true" />知识树/图谱</RouterLink>
    </nav>

    <CreateSavedView v-if="workspaceId && !readOnly" :key="workspaceId" v-model="createViewOpen" :workspace-id="workspaceId" :nodes="flatNodes" />
    <CommandPalette :open="overlay === 'commands'" :commands="commands" :workspace-id="workspaceId" @select-hit="openSearchHit" @close="overlay = null" />
    <QuickCapture v-if="workspaceId" :key="workspaceId" :open="overlay === 'capture'" :workspace-id="workspaceId" :nodes="flatNodes" :initial-node-id="captureNodeId" @close="overlay = null" />
  </div>
</template>
