<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { computed, reactive, ref, watch } from 'vue'
import {
  Archive,
  ArchiveRestore,
  ChevronDown,
  Columns3,
  List,
  Plus,
  SlidersHorizontal,
  PanelRight,
} from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useAllWorkflowStatusesQuery,
  useArchiveNodeMutation,
  useEffectiveNodeWorkflowQuery,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUnarchiveNodeMutation,
  useUpdateTaskMutation,
  useWorkspaceGraphQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import type { TaskResponse, UUID, WorkflowStatusCategory } from '@/api/types'
import { useTaskHotkeys, type TaskShortcut } from '@/composables/useHotkeys'
import NodeOverviewTab from '@/modules/nodes/NodeOverviewTab.vue'
import NodeWorkflowPanel from '@/modules/integration/NodeWorkflowPanel.vue'
import ReviewSection from '@/modules/planning/ReviewSection.vue'
import NodeTaskBoard from '@/modules/nodes/NodeTaskBoard.vue'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import AnchoredPopover from '@/components/AnchoredPopover.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import QuickTaskForm from '@/modules/nodes/QuickTaskForm.vue'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import TaskQuickActionModal from '@/modules/tasks/TaskQuickActionModal.vue'
import TaskRow from '@/modules/tasks/TaskRow.vue'
import {
  DEFAULT_TASK_FILTERS,
  filterTasks,
  groupTasks,
  PRIORITY_META,
  PRIORITY_ORDER,
  type TaskFilterState,
  type TaskGroupBy,
} from '@/modules/tasks/taskGrouping'
import { collectDescendantIds, findTreeNodeById, flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const nodeId = computed(() => String(route.params.nodeId ?? ''))

const workspacesQuery = useWorkspacesQuery()
const treeQuery = useKnowledgeTreeQuery(workspaceId, { includeArchived: true })
const graphQuery = useWorkspaceGraphQuery(workspaceId, { includeArchived: true })
const allStatusesQuery = useAllWorkflowStatusesQuery(workspaceId)
const effectiveWorkflowQuery = useEffectiveNodeWorkflowQuery(workspaceId, nodeId)
const archiveNodeMutation = useArchiveNodeMutation()
const unarchiveNodeMutation = useUnarchiveNodeMutation()

const activeWorkspace = computed(
  () => workspacesQuery.data.value?.find((w) => w.id === workspaceId.value) ?? null,
)
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const currentFlatNode = computed(() => flatNodes.value.find((row) => row.id === nodeId.value) ?? null)
const currentNode = computed(() => findTreeNodeById(treeQuery.data.value ?? [], nodeId.value))
const isNodeArchived = computed(() => Boolean(currentNode.value?.archivedAt))
const archiveBusy = computed(() => archiveNodeMutation.isPending.value || unarchiveNodeMutation.isPending.value)

async function handleArchiveCurrentNode() {
  const node = currentNode.value
  if (!node || !workspaceId.value || archiveBusy.value) return
  try {
    await archiveNodeMutation.mutateAsync({ workspaceId: workspaceId.value, args: [node.id, { version: node.version }] })
    store.pushToast(`已归档「${node.name}」及其子板块`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleUnarchiveCurrentNode() {
  const node = currentNode.value
  if (!node || !workspaceId.value || archiveBusy.value) return
  try {
    await unarchiveNodeMutation.mutateAsync({ workspaceId: workspaceId.value, args: [node.id, { version: node.version }] })
    store.pushToast(`已取消归档「${node.name}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
const graphNodesMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n])))
const nodeColorMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n.defaultColorKey])))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))
const currentGraphNode = computed(() => graphNodesMap.value.get(nodeId.value) ?? null)
const allStatuses = computed(() => allStatusesQuery.data.value ?? [])
const statuses = computed(
  () => effectiveWorkflowQuery.data.value?.statuses ?? allStatuses.value.filter((s) => s.scopeNodeId === null),
)
const statusMap = computed(() => new Map(allStatuses.value.map((s) => [s.id, s])))

// Tab state synced with ?tab=
const activeTab = computed<'overview' | 'tasks'>({
  get: () => route.query.tab === 'tasks' ? 'tasks' : 'overview',
  set: (tab) => {
    void router.replace({ query: { ...route.query, tab }, hash: '' })
  },
})

const viewMode = ref<'list' | 'board'>('list')
const subtreeOverride = ref<boolean | null>(null)
const filteredNode = ref<UUID | null>(null)
const includeSubtree = computed({
  get: () => subtreeOverride.value ?? Boolean(currentNode.value?.children.length),
  set: (value: boolean) => { subtreeOverride.value = value; if (!value) filteredNode.value = null },
})
const groupBy = ref<TaskGroupBy>('status')
const childScope = computed(() => {
  const child = filteredNode.value && findTreeNodeById(treeQuery.data.value ?? [], filteredNode.value)
  return child ? new Set([child.id, ...collectDescendantIds(child)]) : null
})
const groups = [{ value: 'status', label: '按状态分组' }, { value: 'node', label: '按板块分组' }, { value: 'priority', label: '按优先级分组' }] as const
const tabs = [{ value: 'overview', label: '概览' }, { value: 'tasks', label: '任务' }] as const
const overviewScroll = ref<HTMLElement>()
const activeAnchor = ref('')
const targetActivityId = computed(() => route.hash.startsWith('#activity-') ? route.hash.slice('#activity-'.length) : undefined)
let scrollObserver: MutationObserver | undefined

function revealActivity(id?: UUID) {
  const hash = id ? '#activity-' + id : '#learning-activity'
  if (activeTab.value === 'overview' && route.hash === hash) {
    scrollToActivity(hash)
    return
  }
  void router.replace({ query: { ...route.query, tab: 'overview' }, hash })
}

function scrollToActivity(hash: string) {
  const container = overviewScroll.value
  if (!container || !hash) return
  scrollObserver?.disconnect()
  activeAnchor.value = hash
  const reveal = () => {
    const target = container.querySelector('#' + CSS.escape(hash.slice(1)))
    if (!target) return false
    target.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth', block: 'start' })
    return true
  }
  if (reveal()) return
  container.querySelector('#learning-activity')?.scrollIntoView({ block: 'start' })
  scrollObserver = new MutationObserver(() => {
    if (activeAnchor.value === hash && reveal()) scrollObserver?.disconnect()
  })
  scrollObserver.observe(container, { childList: true, subtree: true })
}

watch([() => route.query.tab, () => route.hash, overviewScroll], ([tab, hash], _, cleanup) => {
  cleanup(() => scrollObserver?.disconnect())
  if (tab === 'activity' && route.name === 'node') {
    void router.replace({ query: { ...route.query, tab: 'overview' }, hash: '#learning-activity' })
  } else if (tab !== 'tasks' && (hash === '#learning-activity' || hash.startsWith('#activity-'))) {
    scrollToActivity(hash)
  }
}, { immediate: true, flush: 'post' })
const filters = reactive<TaskFilterState>({ ...DEFAULT_TASK_FILTERS })
const effectiveScope = ref(false)

const tasksQuery = useTasksQuery(
  () => activeTab.value === 'tasks' && currentNode.value ? workspaceId.value : null,
  computed(() => ({
    nodeId: nodeId.value || undefined,
    includeSubtree: includeSubtree.value || Boolean(filteredNode.value),
    includeSnoozed: effectiveScope.value,
  })),
)

const updateTask = useUpdateTaskMutation()

const filteredTasks = computed(() => filterTasks(tasksQuery.data.value ?? [], filters)
  .filter((task) => !childScope.value || (task.nodeId !== null && childScope.value.has(task.nodeId)))
  .filter((task) => {
    if (!effectiveScope.value) return true
    const category = statusMap.value.get(task.statusId)?.category
    return category && category !== 'canceled' && (!task.archivedAt || category === 'done')
  }))
const hiddenCount = computed(() => Math.max(0, filterTasks(tasksQuery.data.value ?? [], {
  ...DEFAULT_TASK_FILTERS, showArchived: filters.showArchived,
}).length - filteredTasks.value.length))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, groupBy.value, statuses.value, nodeColorMap.value, nodeNameMap.value),
)
const selectedGroup = ref<string | null>(null)
const quickStatus = ref<UUID>()
const quickNodeId = ref<UUID>()
function openQuick(group?: string, status?: UUID, target?: UUID) {
  selectedGroup.value = group ?? null
  quickStatus.value = status
  quickNodeId.value = target
  collapsedGroups.value[group ?? ''] = false
  creatingTask.value = true
}
function clearFilters() {
  effectiveScope.value = false
  Object.assign(filters, DEFAULT_TASK_FILTERS)
  subtreeOverride.value = null
  filteredNode.value = null
}

function showProgress(category: WorkflowStatusCategory | null) {
  const status = statuses.value.find((item) => item.category === category)
  clearFilters()
  effectiveScope.value = true
  subtreeOverride.value = true
  filters.showArchived = true
  filters.statusId = status?.id ?? ''
  if (status) collapsedGroups.value[status.id] = false
  activeTab.value = 'tasks'
}

function createInNode(id: UUID) {
  activeTab.value = 'tasks'
  openQuick(undefined, undefined, id)
}

const collapsedGroups = ref<Record<string, boolean>>({})
const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = useTaskPanel()
const quickAction = ref<TaskShortcut | null>(null)

// Quick inline task creation
const creatingTask = ref(false)

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

watch(nodeId, () => {
  selectedTaskId.value = null
  clearFilters()
  creatingTask.value = false
})

useTaskHotkeys((action) => {
  if (readOnly.value) return false
  if (activeTab.value !== 'tasks' || !selectedTask.value) return false
  quickAction.value = action
  return true
})

function handleSelectTask(task: TaskResponse) {
  selectedTaskId.value = task.id
  drawerTaskId.value = task.id
}

async function handleToggleDone(task: TaskResponse) {
  const current = statusMap.value.get(task.statusId)
  const doneSt = statuses.value.find((s) => s.category === 'done')
  const todoSt = statuses.value.find((s) => s.category === 'todo') ?? statuses.value.find((s) => s.category === 'backlog')
  const nextStatus = current?.category === 'done' ? todoSt : doneSt
  if (!nextStatus) return
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { statusId: nextStatus.id, version: task.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleMoveStatus(task: TaskResponse, statusId: UUID) {
  if (readOnly.value) return
  if (task.statusId === statusId) return
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { statusId, version: task.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function onTaskCreated(id: UUID) {
  creatingTask.value = false
  selectedTaskId.value = id
  drawerTaskId.value = id
  store.pushToast('已新建板块任务', 'success')
}

function toggleGroup(key: string) {
  collapsedGroups.value = { ...collapsedGroups.value, [key]: !collapsedGroups.value[key] }
}

const activeFilterCount = computed(() => {
  let count = 0
  if (filters.statusId) count++
  if (filters.priority) count++
  if (filters.onlyUnblocked) count++
  if (filters.showArchived) count++
  if (subtreeOverride.value !== null && includeSubtree.value !== Boolean(currentNode.value?.children.length)) count++
  if (filteredNode.value) count++
  if (effectiveScope.value) count++
  return count
})
</script>

<template>
  <div class="node-workspace">
    <div v-if="treeQuery.isLoading.value" class="wb-empty">
      <p role="status" class="text-[var(--text-muted)]">正在加载知识板块…</p>
    </div>
    <div v-else-if="!currentNode" class="wb-empty">
      <p class="text-[var(--text-secondary)]">未找到该知识板块，可能已被移动或移入回收站。</p>
      <RouterLink to="/" class="wb-button wb-primary">返回知识图谱</RouterLink>
    </div>
    <template v-else>
      <header class="los-node-tabs">
        <nav aria-label="板块视图切换" class="los-tabs">
          <button v-for="tab in tabs" :key="tab.value" type="button"
            :aria-current="activeTab === tab.value ? 'page' : undefined" @click="activeTab = tab.value">{{ tab.label }}</button>
        </nav>
        <div class="los-node-actions">
          <NodeWorkflowPanel
            v-if="workspaceId && currentNode"
            :workspace-id="workspaceId"
            :node-id="currentNode.id"
            :node-name="currentNode.name"
          />
          <template v-if="activeTab === 'tasks'">
            <div class="segmented-toggle" role="group" aria-label="任务展示模式">
              <button type="button" aria-label="列表" :aria-pressed="viewMode === 'list'" @click="viewMode = 'list'"><List class="size-4" /></button>
              <button type="button" aria-label="看板" :aria-pressed="viewMode === 'board'" @click="viewMode = 'board'"><Columns3 class="size-4" /></button>
            </div>
            <AnchoredPopover label="筛选任务" :width="290" role="dialog" trigger-class="wb-button">
              <template #trigger>
                <SlidersHorizontal class="size-3.5" aria-hidden="true" />
                <span>筛选</span>
                <span
                  v-if="activeFilterCount"
                  class="rounded-full bg-[var(--accent)] px-1.5 py-0.2 font-mono text-[10px] text-white"
                >
                  {{ activeFilterCount }}
                </span>
              </template>
              <template #default="{ close }">
                <div class="space-y-3 p-2 text-xs">
                  <div class="flex items-center justify-between gap-2">
                    <span class="font-medium text-[var(--text-primary)]">筛选当前板块任务</span>
                    <button
                      v-if="activeFilterCount"
                      type="button"
                      class="text-[11px] text-[var(--accent)] hover:underline"
                      @click="clearFilters"
                    >
                      重置全部
                    </button>
                  </div>
                  <div class="grid gap-2">
                    <div class="flex items-center justify-between gap-2">
                      <span class="text-[var(--text-muted)]">状态</span>
                      <ChoiceMenu
                        v-model="filters.statusId"
                        label="按状态筛选"
                        :options="[{ value: '', label: '全部状态' }, ...statuses.map((status) => ({ value: status.id, label: status.name }))]"
                      />
                    </div>
                    <div class="flex items-center justify-between gap-2">
                      <span class="text-[var(--text-muted)]">优先级</span>
                      <ChoiceMenu
                        v-model="filters.priority"
                        label="按优先级筛选"
                        :options="[{ value: '', label: '全部优先级' }, ...PRIORITY_ORDER.map((value) => ({ value, label: PRIORITY_META[value].label }))]"
                      />
                    </div>
                  </div>
                  <div class="grid gap-1.5 border-t border-[var(--border-subtle)] pt-2">
                    <label class="filter-check">
                      <input v-model="filters.onlyUnblocked" type="checkbox" />
                      <span>仅未阻塞</span>
                    </label>
                    <label class="filter-check">
                      <input v-model="includeSubtree" type="checkbox" />
                      <span>包含子板块</span>
                    </label>
                    <label class="filter-check">
                      <input v-model="filters.showArchived" type="checkbox" />
                      <span>显示已归档</span>
                    </label>
                  </div>
                  <div class="flex justify-end border-t border-[var(--border-subtle)] pt-2">
                    <button type="button" class="wb-button" @click="close(true)">完成</button>
                  </div>
                </div>
              </template>
            </AnchoredPopover>
            <button
              v-if="activeFilterCount"
              type="button"
              class="wb-badge cursor-pointer hover:bg-[var(--bg-surface-hover)]"
              title="清除所有筛选条件"
              @click="clearFilters"
            >
              已筛选 {{ activeFilterCount }} ×
            </button>
            <ChoiceMenu v-if="viewMode === 'list'" v-model="groupBy" label="分组方式" :options="groups" />
            <button v-if="!readOnly && !isNodeArchived" type="button" class="wb-icon" aria-label="新建任务" @click="openQuick()"><Plus class="size-4" /></button>
          </template>
          <button
            v-if="!readOnly && !isNodeArchived"
            type="button"
            class="wb-button"
            :disabled="archiveBusy || readOnly"
            @click="handleArchiveCurrentNode"
          >
            <Archive class="size-3.5" /> 归档板块
          </button>
          <button type="button" class="wb-icon" aria-label="板块属性栏" :aria-pressed="store.inspectorOpen" @click="store.toggleInspector()">
            <PanelRight class="size-4" />
          </button>
        </div>
      </header>
      <div
        v-if="isNodeArchived"
        class="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border-subtle)] bg-[var(--bg-elevated)] px-4 py-2 text-xs text-[var(--text-secondary)]"
        role="status"
      >
        <span class="inline-flex items-center gap-1.5">
          <Archive class="size-3.5 shrink-0 text-[var(--text-muted)]" />
          此知识板块已归档（只读状态，不可新建子板块或任务），已完成任务仍保留在父板块历史统计中。
        </span>
        <button
          type="button"
          class="wb-button wb-primary"
          :disabled="archiveBusy || readOnly"
          @click="handleUnarchiveCurrentNode"
        >
          <ArchiveRestore class="size-3.5" /> 取消归档
        </button>
      </div>
      <div class="los-node-split" :class="{ 'has-inspector': store.inspectorOpen }">
        <div v-if="activeTab === 'overview'" ref="overviewScroll" class="los-node-scroll">
          <NodeOverviewTab mode="document" :workspace-id="workspaceId" :workspace="activeWorkspace"
            :node="currentNode" :graph-node="currentGraphNode" :graph-nodes-map="graphNodesMap"
            :flat-nodes="flatNodes" :statuses="statuses" :node-path="currentFlatNode?.pathLabel ?? currentNode.name"
            :target-activity-id="targetActivityId" @open-task="(id) => { drawerTaskId = id; selectedTaskId = id }" />
          <div class="mx-auto max-w-[760px] px-6 pb-8">
            <ReviewSection :workspace-id="workspaceId" :node-id="currentNode.id" />
          </div>
        </div>
        <div v-else class="node-tasks-pane">
          <QuickTaskForm v-if="!readOnly && creatingTask && !selectedGroup" :key="quickNodeId ?? filteredNode ?? nodeId" :workspace-id="workspaceId"
            :target-node-id="quickNodeId ?? filteredNode ?? nodeId" :status-id="quickStatus"
            @created="onTaskCreated" @cancel="creatingTask = false" />
          <!-- Task Content -->
          <div class="relative min-h-0 flex-1 overflow-auto">
            <div
              v-if="tasksQuery.isFetching.value && !tasksQuery.isLoading.value"
              class="sticky top-0 z-10 h-0.5 w-full overflow-hidden bg-[var(--accent-soft)]"
              aria-hidden="true"
            >
              <div class="h-full w-1/3 animate-pulse bg-[var(--accent)]" />
            </div>
            <p v-if="tasksQuery.isLoading.value" role="status" class="p-6 text-xs text-[var(--text-muted)]">
              正在加载任务…
            </p>
            <div v-else-if="tasksQuery.isError.value" role="alert" class="p-6 flex items-center gap-2">
              <span class="wb-error text-xs">{{ normalizeApiError(tasksQuery.error.value).message }}</span>
              <button type="button" class="wb-button" @click="tasksQuery.refetch()">重试</button>
            </div>
            <NodeTaskBoard
              v-else-if="viewMode === 'board'"
              :tasks="filteredTasks"
              :statuses="statuses"
              :selected-task-id="selectedTaskId"
              @select="handleSelectTask"
              @move-status="handleMoveStatus"
            />
            <div v-else-if="!groupedTasks.length" class="p-8 text-center text-xs text-[var(--text-muted)]">
              当前筛选下暂无任务
            </div>
            <div v-else class="task-groups">
              <section v-for="group in groupedTasks" :key="group.key" class="task-group">
                <div class="los-group-header"><button
                  type="button"
                  class="task-group-head"
                  :aria-expanded="!collapsedGroups[group.key]"
                  @click="toggleGroup(group.key)"
                >
                  <ChevronDown
                    class="size-3.5 text-[var(--text-muted)]"
                    :class="{ '-rotate-90': collapsedGroups[group.key] }"
                  />
                  <span class="status-dot" :style="{ backgroundColor: group.colorVar }" />
                  <span class="font-medium text-[var(--text-primary)]">{{ group.label }}</span>
                  <span class="ml-1 font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ group.count }}</span>
                </button>
                  <button v-if="!readOnly && group.statusId && !isNodeArchived" type="button" class="wb-icon mr-2" :aria-label="'新建' + group.label + '任务'"
                    @click="openQuick(group.key, group.statusId)"><Plus class="size-3.5" /></button>
                </div>
                <div v-if="!collapsedGroups[group.key]">
                  <QuickTaskForm v-if="!readOnly && creatingTask && selectedGroup === group.key" :workspace-id="workspaceId"
                    :target-node-id="filteredNode ?? nodeId" :status-id="quickStatus"
                    @created="onTaskCreated" @cancel="creatingTask = false" />
                  <TaskRow
                    v-for="task in group.tasks"
                    :key="task.id"
                    :task="task"
                    :status="statusMap.get(task.statusId)"
                    :selected="selectedTaskId === task.id"
                    :show-node-pill="includeSubtree && task.nodeId !== nodeId"
                    :node-color-key="task.nodeId ? nodeColorMap.get(task.nodeId) : undefined"
                    :node-label="task.nodeId ? nodeNameMap.get(task.nodeId) : null"
                    :show-priority="true"
                    @select="handleSelectTask"
                    :read-only="readOnly"
                    @toggle-done="handleToggleDone"
                    @open-node="(id) => router.push({ name: 'node', params: { nodeId: id } })"
                  />
                </div>
              </section>
            </div>
            <p v-if="hiddenCount && !tasksQuery.isError.value" class="los-filter-hidden">
              {{ hiddenCount }} 项任务已被筛选隐藏
              <button type="button" class="wb-button" @click="clearFilters">清除筛选 ×</button>
            </p>
          </div>
        </div>
        <NodeOverviewTab v-if="store.inspectorOpen" mode="inspector" :workspace-id="workspaceId" :workspace="activeWorkspace"
          :node="currentNode" :graph-node="currentGraphNode" :graph-nodes-map="graphNodesMap"
          :flat-nodes="flatNodes" :statuses="statuses" :node-path="currentFlatNode?.pathLabel ?? currentNode.name"
          :tasks-active="activeTab === 'tasks'" :filtered-node-id="filteredNode"
          @filter-node="filteredNode = $event" @switch-to-activity="revealActivity" @filter-status="showProgress" @create-task="createInNode" />
      </div>

      <!-- Full-height Task Detail Drawer -->
      <TaskDetailDrawer
        v-if="drawerTaskId && workspaceId"
        :workspace-id="workspaceId"
        :task-id="drawerTaskId" :task-order="groupedTasks.flatMap((group) => group.tasks.map((task) => task.id))"
        :statuses="statuses"
        :nodes="flatNodes"
        @close="drawerTaskId = null"
        @select-task="(id) => { drawerTaskId = id; selectedTaskId = id }"
      />

      <TaskQuickActionModal
        :action="quickAction"
        :task="selectedTask"
        :statuses="statuses"
        :nodes="flatNodes"
        @close="quickAction = null"
      />
    </template>
  </div>
</template>
