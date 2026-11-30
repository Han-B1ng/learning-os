<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Box, ChevronDown, ChevronRight, Layers, PanelLeft, Search, SquarePen, X } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useHealthQuery, useInboxQuery, useKnowledgeTreeQuery, useViewsQuery, useWorkspacesQuery } from '@/api/queries'
import { useHotkeys } from '@/composables/useHotkeys'
import QuickCapture from '@/modules/inbox/QuickCapture.vue'
import KnowledgeTreePanel from '@/modules/tree/KnowledgeTreePanel.vue'
import { flattenKnowledgeTree, type FlatTreeOption } from '@/modules/tree/treeUtils'
import CommandPalette from '@/modules/workbench/CommandPalette.vue'
import { personalNavigation, themeOptions, workspaceNavigation } from '@/modules/workbench/navigation'
import WorkspaceSwitcher from '@/modules/workspace/WorkspaceSwitcher.vue'
import { clampSidebar, useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()
const route = useRoute()
const router = useRouter()
const theme = themeOptions
const workspaces = useWorkspacesQuery()
const health = useHealthQuery()
const workspaceList = computed(() => workspaces.data.value ?? [])
const activeWorkspace = computed(() => workspaceList.value.find((space) => space.id === store.activeWorkspaceId) ?? null)
const workspaceId = computed(() => activeWorkspace.value?.id ?? null)
const tree = useKnowledgeTreeQuery(workspaceId)
const inbox = useInboxQuery(workspaceId)
const views = useViewsQuery(workspaceId)
const flatNodes = computed(() => flattenKnowledgeTree(tree.data.value ?? []))
const savedViews = computed(() => views.data.value ?? [])
const count = computed(() => inbox.data.value?.length ?? 0)
const switcher = ref<InstanceType<typeof WorkspaceSwitcher> | null>(null)
const treePanel = ref<InstanceType<typeof KnowledgeTreePanel> | null>(null)
const workspaceOpen = ref(true)
const viewsOpen = ref(true)
const overlay = ref<'commands' | 'capture' | null>(null)
const captureNodeId = ref<string>()
const benchmark = computed(() => route.name === 'graph-benchmark')
const navigation = [...personalNavigation, ...Object.values(workspaceNavigation)]
const title = computed(() => {
  if (route.name === 'node') return flatNodes.value.find((row) => row.id === route.params.nodeId)?.pathLabel ?? '知识板块'
  if (route.name === 'saved-view') return '视图'
  if (route.name === 'activity' || route.name === 'trash') return '活动与回收站'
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

const backendStatus = computed(() => {
  if (health.isPending.value) return '检测中…'
  if (health.isError.value) {
    return normalizeApiError(health.error.value).status === 503 ? '服务降级' : '未连接'
  }
  return health.data.value?.status?.toLowerCase() === 'up' ? '正常' : '异常'
})

store.initThemeSync()

watch(workspaceList, (list) => {
  if (!workspaces.isSuccess.value) return
  if (!list.some((space) => space.id === store.activeWorkspaceId)) {
    store.setActiveWorkspaceId(list[0]?.id ?? null)
  }
}, { immediate: true })

watch(() => route.fullPath, () => {
  if (window.matchMedia('(max-width: 620px)').matches && !store.sidebarCollapsed) {
    store.toggleSidebar()
  }
})

function switchWorkspace(id: string) {
  if (store.activeWorkspaceId === id) return
  overlay.value = null
  store.setActiveWorkspaceId(id)
  if (route.name === 'node' || route.name === 'saved-view') void router.push('/')
}

function openCapture() {
  if (!workspaceId.value) return false
  captureNodeId.value = route.name === 'node' && flatNodes.value.some((row) => row.id === route.params.nodeId)
    ? String(route.params.nodeId)
    : undefined
  overlay.value = 'capture'
  return true
}

const commands = computed(() => [
  ...(workspaceId.value ? [
    { id: 'create-task', label: '新建任务', hint: 'C', run: openCapture },
    { id: 'create-node', label: '新建知识板块', run: () => treePanel.value?.openCreate() },
  ] : []),
  { id: 'shortcuts', label: '任务快捷键 · S 状态 / P 优先级 / M 归板块 / H 暂缓', hint: '?', run: () => undefined },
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
  <div class="workbench" :class="{ 'sidebar-collapsed': store.sidebarCollapsed }" :style="{ '--los-sidebar-width': store.sidebarWidth + 'px' }">
    <aside class="wb-sidebar" :inert="store.sidebarCollapsed" aria-label="工作台侧栏">
      <div class="wb-sidebar-header">
        <WorkspaceSwitcher ref="switcher" :workspaces="workspaceList" :active-workspace="activeWorkspace" :health="backendStatus" @switch="switchWorkspace" />
        <button class="wb-icon" type="button" aria-label="搜索命令" aria-keyshortcuts="Meta+K Control+K" title="搜索命令（⌘K / Ctrl+K）" @click="overlay = 'commands'">
          <Search class="size-4" />
        </button>
        <button class="wb-icon wb-outlined" type="button" aria-label="快速新建" aria-keyshortcuts="C" title="快速新建（C）" :disabled="!workspaceId" @click="openCapture">
          <SquarePen class="size-4" />
        </button>
      </div>

      <nav class="wb-sidebar-navigation" aria-label="工作台导航">
        <RouterLink v-for="item in personalNavigation" :key="item.name" class="wb-row" :to="item.to">
          <component :is="item.icon" class="size-4 shrink-0" />
          {{ item.label }}
          <span v-if="item.name === 'inbox' && inbox.data.value" class="ml-auto font-mono text-[11px] text-[var(--text-muted)]">{{ count }}</span>
        </RouterLink>

        <section class="wb-nav-section" aria-label="工作空间">
          <button type="button" class="wb-section-label" :aria-expanded="workspaceOpen" @click="workspaceOpen = !workspaceOpen">
            工作空间 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !workspaceOpen }" />
          </button>
          <template v-if="workspaceOpen">
            <RouterLink class="wb-row" :to="workspaceNavigation.dashboard.to">
              <component :is="workspaceNavigation.dashboard.icon" class="size-4" /> 仪表盘
            </RouterLink>
            <button class="wb-row w-full" type="button" :aria-expanded="viewsOpen" @click="viewsOpen = !viewsOpen">
              <Layers class="size-4" /> 视图 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !viewsOpen }" />
            </button>
            <ul v-if="viewsOpen && workspaceId">
              <li v-for="view in savedViews" :key="view.id">
                <RouterLink class="wb-row pl-5!" :to="{ name: 'saved-view', params: { viewId: view.id } }">
                  <Layers class="size-4 shrink-0" /><span class="truncate">{{ view.name }}</span>
                </RouterLink>
              </li>
              <li v-if="views.isError.value">
                <button class="wb-button ml-5" type="button" @click="views.refetch()">重试加载视图</button>
              </li>
            </ul>
            <RouterLink class="wb-row" :to="workspaceNavigation.ai.to">
              <component :is="workspaceNavigation.ai.icon" class="size-4" /> AI 连接
            </RouterLink>
            <RouterLink class="wb-row" :to="workspaceNavigation.trash.to" aria-label="更多：回收站">
              <component :is="workspaceNavigation.trash.icon" class="size-4" /> 更多 / 回收站
            </RouterLink>
          </template>
        </section>

        <KnowledgeTreePanel v-if="workspaceId" :key="workspaceId" ref="treePanel" :workspace-id="workspaceId" />
      </nav>
      <div v-if="!store.sidebarCollapsed" class="los-sidebar-resize" role="separator" tabindex="0"
        aria-label="调整侧栏宽度" aria-orientation="vertical" :aria-valuenow="store.sidebarWidth" :aria-valuemin="210" :aria-valuemax="340"
        @pointerdown.prevent="resizeSidebar" @keydown.left.prevent="store.setSidebarWidth(store.sidebarWidth - 10)"
        @keydown.right.prevent="store.setSidebarWidth(store.sidebarWidth + 10)" />
    </aside>

    <div class="wb-main">
      <header class="wb-topbar">
        <button type="button" class="wb-icon" :aria-label="store.sidebarCollapsed ? '展开侧栏' : '收起侧栏'" aria-keyshortcuts="[" @click="store.toggleSidebar()">
          <PanelLeft class="size-4" />
        </button>
        <nav v-if="breadcrumbs.length" class="los-breadcrumb" aria-label="知识树路径">
          <RouterLink to="/">知识树</RouterLink>
          <template v-for="(node, index) in breadcrumbs" :key="node.id">
            <ChevronRight class="size-3 shrink-0" aria-hidden="true" />
            <RouterLink v-if="index < breadcrumbs.length - 1" :to="{ name: 'node', params: { nodeId: node.id } }" :title="node.name">
              <Box class="size-3 shrink-0" aria-hidden="true" /><span class="truncate">{{ node.name }}</span>
            </RouterLink>
            <span v-else class="truncate" aria-current="page" :title="node.name">{{ node.name }}</span>
          </template>
        </nav>
        <span v-else class="min-w-0 flex-1 truncate font-medium">{{ title }}</span>
        <template v-if="store.sidebarCollapsed">
          <button class="wb-icon" type="button" aria-label="搜索命令" @click="overlay = 'commands'"><Search class="size-4" /></button>
          <button class="wb-icon" type="button" aria-label="快速新建" :disabled="!workspaceId" @click="openCapture"><SquarePen class="size-4" /></button>
        </template>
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

    <CommandPalette :open="overlay === 'commands'" :commands="commands" @close="overlay = null" />
    <QuickCapture v-if="workspaceId" :key="workspaceId" :open="overlay === 'capture'" :workspace-id="workspaceId" :nodes="flatNodes" :initial-node-id="captureNodeId" @close="overlay = null" />

    <div class="wb-toasts" aria-live="polite">
      <div v-for="toast in store.toasts" :key="toast.id" class="wb-toast" :class="{ 'wb-error': toast.kind === 'error' }">
        <span>{{ toast.message }}</span>
        <button type="button" class="wb-icon" aria-label="关闭通知" @click="store.dismissToast(toast.id)"><X class="size-4" /></button>
      </div>
    </div>
  </div>
</template>
