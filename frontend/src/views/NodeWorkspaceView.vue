<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import {
  ChevronDown,
  Columns3,
  List,
  Plus,
  SlidersHorizontal,
  Star,
} from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useCreateTaskMutation,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateNodeMutation,
  useUpdateTaskMutation,
  useWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import type { TaskPriority, TaskResponse, UUID } from '@/api/types'
import { useTaskHotkeys, type TaskShortcut } from '@/composables/useHotkeys'
import NodeOverviewTab from '@/modules/nodes/NodeOverviewTab.vue'
import NodeTaskBoard from '@/modules/nodes/NodeTaskBoard.vue'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import TaskHotkeyBar from '@/modules/tasks/TaskHotkeyBar.vue'
import TaskQuickActionModal from '@/modules/tasks/TaskQuickActionModal.vue'
import TaskRow from '@/modules/tasks/TaskRow.vue'
import {
  DEFAULT_TASK_FILTERS,
  filterTasks,
  groupTasks,
  PRIORITY_META,
  PRIORITY_ORDER,
  type TaskFilterState,
} from '@/modules/tasks/taskGrouping'
import { findTreeNodeById, flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const nodeId = computed(() => String(route.params.nodeId ?? ''))

const workspacesQuery = useWorkspacesQuery()
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const graphQuery = useWorkspaceGraphQuery(workspaceId)
const statusesQuery = useWorkflowStatusesQuery(workspaceId)

const activeWorkspace = computed(
  () => workspacesQuery.data.value?.find((w) => w.id === workspaceId.value) ?? null,
)
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const currentFlatNode = computed(() => flatNodes.value.find((row) => row.id === nodeId.value) ?? null)
const currentNode = computed(() => findTreeNodeById(treeQuery.data.value ?? [], nodeId.value))
const parentFlatNode = computed(() =>
  currentNode.value?.parentId
    ? flatNodes.value.find((row) => row.id === currentNode.value?.parentId) ?? null
    : null,
)
const graphNodesMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n])))
const nodeColorMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n.defaultColorKey])))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))
const currentGraphNode = computed(() => graphNodesMap.value.get(nodeId.value) ?? null)
const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))

// Tab state synced with ?tab=
const activeTab = computed<'overview' | 'tasks'>({
  get: () => (route.query.tab === 'tasks' ? 'tasks' : 'overview'),
  set: (tab) => {
    void router.replace({ query: { ...route.query, tab } })
  },
})

const viewMode = ref<'list' | 'board'>('list')
const includeSubtree = ref(false)
const filtersOpen = ref(false)
const filters = reactive<TaskFilterState>({ ...DEFAULT_TASK_FILTERS })

const tasksQuery = useTasksQuery(
  workspaceId,
  computed(() => ({
    nodeId: nodeId.value || undefined,
    includeSubtree: includeSubtree.value,
  })),
)

const updateNode = useUpdateNodeMutation()
const updateTask = useUpdateTaskMutation()
const createTask = useCreateTaskMutation()

const filteredTasks = computed(() => filterTasks(tasksQuery.data.value ?? [], filters))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, 'status', statuses.value, nodeColorMap.value, nodeNameMap.value),
)

const collapsedGroups = ref<Record<string, boolean>>({})
const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = ref<UUID | null>(null)
const quickAction = ref<TaskShortcut | null>(null)

// Quick inline task creation
const creatingTask = ref(false)
const newTaskTitle = ref('')

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

watch(nodeId, () => {
  selectedTaskId.value = null
  drawerTaskId.value = null
  creatingTask.value = false
  newTaskTitle.value = ''
})

useTaskHotkeys((action) => {
  if (activeTab.value !== 'tasks' || !selectedTask.value) return false
  quickAction.value = action
  return true
})

async function toggleFavorite() {
  const node = currentNode.value
  if (!node || !workspaceId.value || updateNode.isPending.value) return
  try {
    await updateNode.mutateAsync({
      workspaceId: workspaceId.value,
      nodeId: node.id,
      payload: { isFavorite: !node.isFavorite, version: node.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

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

async function submitQuickTask() {
  const title = newTaskTitle.value.trim()
  if (!title || !workspaceId.value || !nodeId.value || createTask.isPending.value) return
  try {
    const todoSt = statuses.value.find((s) => s.category === 'todo')
    const created = await createTask.mutateAsync({
      workspaceId: workspaceId.value,
      payload: { title, nodeId: nodeId.value, statusId: todoSt?.id },
    })
    newTaskTitle.value = ''
    creatingTask.value = false
    selectedTaskId.value = created.id
    store.pushToast('已新建板块任务', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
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
  if (includeSubtree.value) count++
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
      <div class="node-workspace-main">
        <!-- Compact Header -->
        <header class="node-header">
          <div class="flex flex-wrap items-center gap-2.5">
            <h1 class="text-[22px] leading-7 font-semibold text-[var(--text-primary)]">
              {{ currentNode.name }}
            </h1>
            <button
              type="button"
              class="wb-icon"
              :aria-label="currentNode.isFavorite ? '取消星标收藏' : '星标收藏板块'"
              :aria-pressed="currentNode.isFavorite"
              @click="toggleFavorite"
            >
              <Star
                class="size-4"
                :class="currentNode.isFavorite ? 'fill-[var(--status-yellow)] text-[var(--status-yellow)]' : 'text-[var(--text-muted)]'"
              />
            </button>
            <RouterLink
              v-if="parentFlatNode"
              :to="{ name: 'node', params: { nodeId: parentFlatNode.id } }"
              class="text-xs text-[var(--text-muted)] hover:text-[var(--text-primary)]"
            >
              {{ parentFlatNode.name }}
            </RouterLink>
          </div>

          <nav class="node-tabs" aria-label="板块视图切换">
            <button
              type="button"
              class="node-tab"
              :class="{ 'is-active': activeTab === 'overview' }"
              :aria-current="activeTab === 'overview' ? 'page' : undefined"
              @click="activeTab = 'overview'"
            >
              概览
            </button>
            <button
              type="button"
              class="node-tab"
              :class="{ 'is-active': activeTab === 'tasks' }"
              :aria-current="activeTab === 'tasks' ? 'page' : undefined"
              @click="activeTab = 'tasks'"
            >
              任务
            </button>
          </nav>
        </header>

        <!-- Overview Tab -->
        <div v-if="activeTab === 'overview'" class="node-body-scroll">
          <NodeOverviewTab
            :workspace-id="workspaceId"
            :workspace="activeWorkspace"
            :node="currentNode"
            :graph-node="currentGraphNode"
            :graph-nodes-map="graphNodesMap"
            :flat-nodes="flatNodes"
            :node-path="currentFlatNode?.pathLabel ?? currentNode.name"
            @switch-to-tasks="activeTab = 'tasks'"
            @open-task="(id) => { drawerTaskId = id; selectedTaskId = id }"
          />
        </div>

        <!-- Tasks Tab -->
        <div v-else class="node-tasks-pane">
          <div class="view-toolbar">
            <div class="segmented-toggle" role="group" aria-label="任务展示模式">
              <button type="button" :aria-pressed="viewMode === 'list'" @click="viewMode = 'list'">
                <List class="size-3.5" /> 列表
              </button>
              <button type="button" :aria-pressed="viewMode === 'board'" @click="viewMode = 'board'">
                <Columns3 class="size-3.5" /> 看板
              </button>
            </div>

            <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">
              {{ filteredTasks.length }} 项任务
            </span>

            <div class="ml-auto flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                class="wb-button wb-outlined"
                :aria-expanded="filtersOpen"
                @click="filtersOpen = !filtersOpen"
              >
                <SlidersHorizontal class="size-3.5" />
                筛选
                <span v-if="activeFilterCount" class="font-mono text-[11px] tabular-nums">({{ activeFilterCount }})</span>
              </button>
              <button
                type="button"
                class="wb-button wb-primary"
                @click="creatingTask = !creatingTask"
              >
                <Plus class="size-3.5" /> 新建任务
              </button>
            </div>
          </div>

          <!-- Filter Bar -->
          <div v-if="filtersOpen" class="filter-strip">
            <select v-model="filters.statusId" class="wb-field h-7 text-xs" aria-label="按状态筛选">
              <option value="">全部状态</option>
              <option v-for="st in statuses" :key="st.id" :value="st.id">{{ st.name }}</option>
            </select>

            <select v-model="filters.priority" class="wb-field h-7 text-xs" aria-label="按优先级筛选">
              <option value="">全部优先级</option>
              <option v-for="p in PRIORITY_ORDER" :key="p" :value="p as TaskPriority">{{ PRIORITY_META[p].label }}</option>
            </select>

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

            <button
              v-if="activeFilterCount"
              type="button"
              class="wb-button ml-auto"
              @click="Object.assign(filters, DEFAULT_TASK_FILTERS); includeSubtree = false"
            >
              重置
            </button>
          </div>

          <!-- Inline Quick Create -->
          <form v-if="creatingTask" class="quick-create-bar" @submit.prevent="submitQuickTask">
            <input
              v-model="newTaskTitle"
              class="wb-field h-8 min-w-0 flex-1"
              maxlength="300"
              placeholder="输入任务标题，Enter 创建…"
              aria-label="新建板块任务标题"
              autofocus
            />
            <button type="submit" class="wb-button wb-primary" :disabled="!newTaskTitle.trim() || createTask.isPending.value">
              创建
            </button>
            <button type="button" class="wb-button" @click="creatingTask = false">取消</button>
          </form>

          <!-- Task Content -->
          <div class="min-h-0 flex-1 overflow-auto">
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
                <button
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
                <div v-if="!collapsedGroups[group.key]">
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
                    @toggle-done="handleToggleDone"
                    @open-node="(id) => router.push({ name: 'node', params: { nodeId: id } })"
                  />
                </div>
              </section>
            </div>
          </div>

          <TaskHotkeyBar v-if="viewMode === 'list'" />
        </div>
      </div>

      <!-- Full-height Task Detail Drawer -->
      <TaskDetailDrawer
        v-if="drawerTaskId && workspaceId"
        :workspace-id="workspaceId"
        :task-id="drawerTaskId"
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
