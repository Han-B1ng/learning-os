<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ChevronDown, Layers, Save, SlidersHorizontal, Trash2 } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useDeleteViewMutation,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateTaskMutation,
  useUpdateViewMutation,
  useViewsQuery,
  useWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
} from '@/api/queries'
import type { TaskPriority, TaskResponse, UUID } from '@/api/types'
import { useTaskHotkeys, type TaskShortcut } from '@/composables/useHotkeys'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import TaskHotkeyBar from '@/modules/tasks/TaskHotkeyBar.vue'
import TaskQuickActionModal from '@/modules/tasks/TaskQuickActionModal.vue'
import TaskRow from '@/modules/tasks/TaskRow.vue'
import {
  buildSavedViewConfig,
  DEFAULT_TASK_FILTERS,
  filterTasks,
  groupTasks,
  parseSavedViewConfig,
  PRIORITY_META,
  PRIORITY_ORDER,
  summarizeFilterBadges,
  type TaskFilterState,
  type TaskGroupBy,
} from '@/modules/tasks/taskGrouping'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const viewId = computed(() => String(route.params.viewId ?? ''))

const viewsQuery = useViewsQuery(workspaceId)
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const statusesQuery = useWorkflowStatusesQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const graphQuery = useWorkspaceGraphQuery(workspaceId)

const updateView = useUpdateViewMutation()
const deleteView = useDeleteViewMutation()
const updateTask = useUpdateTaskMutation()

const currentView = computed(() => viewsQuery.data.value?.find((v) => v.id === viewId.value) ?? null)
const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const nodeColorMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n.defaultColorKey])))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))

const filters = reactive<TaskFilterState>({ ...DEFAULT_TASK_FILTERS })
const groupBy = ref<TaskGroupBy>('node')
const filtersOpen = ref(false)
const collapsedGroups = ref<Record<string, boolean>>({})
const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = ref<UUID | null>(null)
const quickAction = ref<TaskShortcut | null>(null)
const confirmingDelete = ref(false)

watch(
  currentView,
  (view) => {
    if (!view) return
    const parsed = parseSavedViewConfig(view)
    Object.assign(filters, parsed.filters)
    groupBy.value = parsed.groupBy
    confirmingDelete.value = false
  },
  { immediate: true },
)

const isDirty = computed(() => {
  if (!currentView.value) return false
  const initial = parseSavedViewConfig(currentView.value)
  return (
    initial.groupBy !== groupBy.value ||
    initial.filters.statusId !== filters.statusId ||
    initial.filters.priority !== filters.priority ||
    initial.filters.onlyUnblocked !== filters.onlyUnblocked ||
    initial.filters.dueFilter !== filters.dueFilter ||
    initial.filters.showArchived !== filters.showArchived
  )
})

const filterBadges = computed(() => summarizeFilterBadges(filters, statuses.value))
const filteredTasks = computed(() => filterTasks(tasksQuery.data.value ?? [], filters))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, groupBy.value, statuses.value, nodeColorMap.value, nodeNameMap.value),
)

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

useTaskHotkeys((action) => {
  if (!selectedTask.value) return false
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

async function handleSaveConfig() {
  const view = currentView.value
  if (!view || !workspaceId.value || updateView.isPending.value) return
  try {
    const { filterConfig, displayConfig } = buildSavedViewConfig(filters, groupBy.value)
    await updateView.mutateAsync({
      workspaceId: workspaceId.value,
      args: [view.id, { filterConfig, displayConfig }],
    })
    store.pushToast('已更新视图配置', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDeleteView() {
  const view = currentView.value
  if (!view || !workspaceId.value || deleteView.isPending.value) return
  try {
    await deleteView.mutateAsync({
      workspaceId: workspaceId.value,
      args: [view.id],
    })
    store.pushToast(`已删除视图「${view.name}」`, 'success')
    void router.push({ name: 'my-tasks' })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function toggleGroup(key: string) {
  collapsedGroups.value = { ...collapsedGroups.value, [key]: !collapsedGroups.value[key] }
}
</script>

<template>
  <div class="node-workspace">
    <div v-if="viewsQuery.isLoading.value" class="wb-empty">
      <p role="status" class="text-[var(--text-muted)]">正在加载视图…</p>
    </div>
    <div v-else-if="!currentView" class="wb-empty">
      <p class="text-[var(--text-secondary)]">未找到该自定义视图，可能已被删除。</p>
      <RouterLink to="/my-tasks" class="wb-button wb-primary">前往我的任务</RouterLink>
    </div>
    <template v-else>
      <div class="node-workspace-main">
        <!-- View Header Bar matching M_CustomViews.png -->
        <div class="view-toolbar">
          <h1 class="text-[15px] font-semibold text-[var(--text-primary)]">{{ currentView.name }}</h1>

          <div v-if="filterBadges.length" class="flex flex-wrap items-center gap-1.5">
            <span v-for="badge in filterBadges" :key="badge" class="wb-badge text-[11px]! py-0.5!">
              {{ badge }}
            </span>
          </div>

          <div class="ml-auto flex flex-wrap items-center gap-1.5">
            <div class="segmented-toggle" role="group" aria-label="视图分组切换">
              <button type="button" :aria-pressed="groupBy === 'node'" @click="groupBy = 'node'">
                <Layers class="size-3.5" /> 按板块
              </button>
              <button type="button" :aria-pressed="groupBy === 'priority'" @click="groupBy = 'priority'">
                按优先级
              </button>
              <button type="button" :aria-pressed="groupBy === 'status'" @click="groupBy = 'status'">
                按状态
              </button>
            </div>

            <button type="button" class="wb-button" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
              <SlidersHorizontal class="size-3.5" /> 筛选
            </button>

            <button
              v-if="isDirty"
              type="button"
              class="wb-button wb-primary"
              :disabled="updateView.isPending.value"
              @click="handleSaveConfig"
            >
              <Save class="size-3.5" /> 保存配置
            </button>

            <template v-if="confirmingDelete">
              <button type="button" class="wb-button wb-error" :disabled="deleteView.isPending.value" @click="handleDeleteView">
                确认删除
              </button>
              <button type="button" class="wb-button" @click="confirmingDelete = false">取消</button>
            </template>
            <button
              v-else
              type="button"
              class="wb-icon"
              aria-label="删除自定义视图"
              title="删除自定义视图"
              @click="confirmingDelete = true"
            >
              <Trash2 class="size-3.5" />
            </button>
          </div>
        </div>

        <!-- Optional Filter Strip -->
        <div v-if="filtersOpen" class="filter-strip">
          <select v-model="filters.statusId" class="wb-field h-7 text-xs" aria-label="按状态筛选">
            <option value="">全部状态</option>
            <option v-for="st in statuses" :key="st.id" :value="st.id">{{ st.name }}</option>
          </select>

          <select v-model="filters.priority" class="wb-field h-7 text-xs" aria-label="按优先级筛选">
            <option value="">全部优先级</option>
            <option v-for="p in PRIORITY_ORDER" :key="p" :value="p as TaskPriority">{{ PRIORITY_META[p].label }}</option>
          </select>

          <select v-model="filters.dueFilter" class="wb-field h-7 text-xs" aria-label="按截止时间筛选">
            <option value="all">全部截止时间</option>
            <option value="overdue">已逾期</option>
            <option value="today">今天到期</option>
            <option value="week">本周内（7天）</option>
            <option value="none">无截止日</option>
          </select>

          <label class="filter-check">
            <input v-model="filters.onlyUnblocked" type="checkbox" />
            <span>仅未阻塞</span>
          </label>

          <label class="filter-check">
            <input v-model="filters.showArchived" type="checkbox" />
            <span>显示已归档</span>
          </label>
        </div>

        <!-- Grouped Task Rows -->
        <div class="min-h-0 flex-1 overflow-auto">
          <p v-if="tasksQuery.isLoading.value" role="status" class="p-6 text-xs text-[var(--text-muted)]">
            正在加载任务…
          </p>
          <div v-else-if="!groupedTasks.length" class="p-8 text-center text-xs text-[var(--text-muted)]">
            当前视图条件下暂无匹配任务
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
                  :show-node-pill="true"
                  :show-priority="true"
                  :node-color-key="task.nodeId ? nodeColorMap.get(task.nodeId) : undefined"
                  :node-label="task.nodeId ? nodeNameMap.get(task.nodeId) : null"
                  @select="handleSelectTask"
                  @toggle-done="handleToggleDone"
                  @open-node="(id) => router.push({ name: 'node', params: { nodeId: id } })"
                />
              </div>
            </section>
          </div>
        </div>

        <TaskHotkeyBar />
      </div>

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
