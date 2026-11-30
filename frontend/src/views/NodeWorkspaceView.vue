<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import {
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
  useCreateTaskMutation,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateTaskMutation,
  useWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import type { TaskResponse, UUID } from '@/api/types'
import { useTaskHotkeys, type TaskShortcut } from '@/composables/useHotkeys'
import NodeOverviewTab from '@/modules/nodes/NodeOverviewTab.vue'
import NodeTaskBoard from '@/modules/nodes/NodeTaskBoard.vue'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import EntityActivity from '@/modules/audit/EntityActivity.vue'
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
const graphNodesMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n])))
const nodeColorMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n.defaultColorKey])))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))
const currentGraphNode = computed(() => graphNodesMap.value.get(nodeId.value) ?? null)
const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))

// Tab state synced with ?tab=
const activeTab = computed<'overview' | 'activity' | 'tasks'>({
  get: () => route.query.tab === 'tasks' || route.query.tab === 'activity' ? route.query.tab : 'overview',
  set: (tab) => {
    void router.replace({ query: { ...route.query, tab } })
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
const tabs = [{ value: 'overview', label: '概览' }, { value: 'activity', label: '动态' }, { value: 'tasks', label: '任务' }] as const
const filtersOpen = ref(false)
const filters = reactive<TaskFilterState>({ ...DEFAULT_TASK_FILTERS })

const tasksQuery = useTasksQuery(
  () => activeTab.value === 'tasks' && currentNode.value ? workspaceId.value : null,
  computed(() => ({
    nodeId: nodeId.value || undefined,
    includeSubtree: includeSubtree.value || Boolean(filteredNode.value),
  })),
)

const updateTask = useUpdateTaskMutation()
const createTask = useCreateTaskMutation()

const filteredTasks = computed(() => filterTasks(tasksQuery.data.value ?? [], filters)
  .filter((task) => !childScope.value || (task.nodeId !== null && childScope.value.has(task.nodeId))))
const hiddenCount = computed(() => Math.max(0, filterTasks(tasksQuery.data.value ?? [], {
  ...DEFAULT_TASK_FILTERS, showArchived: filters.showArchived,
}).length - filteredTasks.value.length))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, groupBy.value, statuses.value, nodeColorMap.value, nodeNameMap.value),
)
const selectedGroup = ref<string | null>(null)
const quickStatus = ref<UUID>()
const taskInput = ref<HTMLInputElement>()
const groupTaskInput = ref<HTMLInputElement[]>([])
function openQuick(group?: string, status?: UUID) {
  selectedGroup.value = group ?? null
  quickStatus.value = status
  collapsedGroups.value[group ?? ''] = false
  creatingTask.value = true
  void nextTick(() => (group ? groupTaskInput.value[0] : taskInput.value)?.focus())
}
function clearFilters() {
  Object.assign(filters, DEFAULT_TASK_FILTERS)
  subtreeOverride.value = null
  filteredNode.value = null
}

const collapsedGroups = ref<Record<string, boolean>>({})
const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = useTaskPanel()
const quickAction = ref<TaskShortcut | null>(null)

// Quick inline task creation
const creatingTask = ref(false)
const newTaskTitle = ref('')

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

watch(nodeId, () => {
  selectedTaskId.value = null
  clearFilters()
  creatingTask.value = false
  newTaskTitle.value = ''
})

useTaskHotkeys((action) => {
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
      payload: { title, nodeId: filteredNode.value ?? nodeId.value, statusId: quickStatus.value ?? todoSt?.id },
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
  if (subtreeOverride.value !== null && includeSubtree.value !== Boolean(currentNode.value?.children.length)) count++
  if (filteredNode.value) count++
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
          <template v-if="activeTab === 'tasks'">
            <div class="segmented-toggle" role="group" aria-label="任务展示模式">
              <button type="button" aria-label="列表" :aria-pressed="viewMode === 'list'" @click="viewMode = 'list'"><List class="size-4" /></button>
              <button type="button" aria-label="看板" :aria-pressed="viewMode === 'board'" @click="viewMode = 'board'"><Columns3 class="size-4" /></button>
            </div>
            <button type="button" class="wb-button" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
              <SlidersHorizontal class="size-3.5" /> 筛选 {{ activeFilterCount || '' }}
            </button>
            <ChoiceMenu v-if="viewMode === 'list'" v-model="groupBy" label="分组方式" :options="groups" />
            <button type="button" class="wb-icon" aria-label="新建任务" @click="openQuick()"><Plus class="size-4" /></button>
          </template>
          <button type="button" class="wb-icon" aria-label="板块属性栏" :aria-pressed="store.inspectorOpen" @click="store.toggleInspector()">
            <PanelRight class="size-4" />
          </button>
        </div>
      </header>
      <div class="los-node-split" :class="{ 'has-inspector': store.inspectorOpen }">
        <div v-if="activeTab === 'overview'" class="los-node-scroll">
          <NodeOverviewTab mode="document" :workspace-id="workspaceId" :workspace="activeWorkspace"
            :node="currentNode" :graph-node="currentGraphNode" :graph-nodes-map="graphNodesMap"
            :flat-nodes="flatNodes" :node-path="currentFlatNode?.pathLabel ?? currentNode.name"
            @open-task="(id) => { drawerTaskId = id; selectedTaskId = id }" />
        </div>
        <div v-else-if="activeTab === 'activity'" class="los-node-scroll">
          <div class="los-node-document">
            <EntityActivity mode="stream" entity-type="knowledge_node" :workspace-id="workspaceId" :entity-id="nodeId"
              :nodes="flatNodes" @open-task="drawerTaskId = $event" />
          </div>
        </div>
        <div v-else class="node-tasks-pane">
          <!-- Filter Bar -->
          <div v-if="filtersOpen" class="filter-strip">
            <ChoiceMenu v-model="filters.statusId" label="按状态筛选"
              :options="[{ value: '', label: '全部状态' }, ...statuses.map((status) => ({ value: status.id, label: status.name }))]" />
            <ChoiceMenu v-model="filters.priority" label="按优先级筛选"
              :options="[{ value: '', label: '全部优先级' }, ...PRIORITY_ORDER.map((value) => ({ value, label: PRIORITY_META[value].label }))]" />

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
              @click="clearFilters"
            >
              重置
            </button>
          </div>

          <form v-if="creatingTask && !selectedGroup" class="quick-create-bar" @submit.prevent="submitQuickTask">
            <input ref="taskInput" v-model="newTaskTitle" class="wb-field min-w-0 flex-1" maxlength="300" aria-label="新建任务标题" placeholder="输入任务标题…" />
            <button type="submit" class="wb-button wb-outlined" :disabled="!newTaskTitle.trim() || createTask.isPending.value">创建</button>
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
                  <button v-if="group.statusId" type="button" class="wb-icon mr-2" :aria-label="'新建' + group.label + '任务'"
                    @click="openQuick(group.key, group.statusId)"><Plus class="size-3.5" /></button>
                </div>
                <div v-if="!collapsedGroups[group.key]">
                  <form v-if="creatingTask && selectedGroup === group.key" class="quick-create-bar" @submit.prevent="submitQuickTask">
                    <input v-model="newTaskTitle" class="wb-field min-w-0 flex-1" maxlength="300" aria-label="新建分组任务标题" placeholder="输入任务标题…"
                      ref="groupTaskInput" />
                    <button type="submit" class="wb-button wb-outlined" :disabled="!newTaskTitle.trim() || createTask.isPending.value">创建</button>
                    <button type="button" class="wb-button" @click="creatingTask = false">取消</button>
                  </form>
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
            <p v-if="hiddenCount && !tasksQuery.isError.value" class="los-filter-hidden">
              {{ hiddenCount }} 项任务已被筛选隐藏
              <button type="button" class="wb-button" @click="clearFilters">清除筛选 ×</button>
            </p>
          </div>
        </div>
        <NodeOverviewTab v-if="store.inspectorOpen" mode="inspector" :workspace-id="workspaceId" :workspace="activeWorkspace"
          :node="currentNode" :graph-node="currentGraphNode" :graph-nodes-map="graphNodesMap"
          :flat-nodes="flatNodes" :node-path="currentFlatNode?.pathLabel ?? currentNode.name"
          :tasks-active="activeTab === 'tasks'" :filtered-node-id="filteredNode"
          @filter-node="filteredNode = $event" @switch-to-activity="activeTab = 'activity'" />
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
