<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import QuickTaskForm from '@/modules/nodes/QuickTaskForm.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { computed, reactive, ref } from 'vue'
import { ChevronDown, Layers, SlidersHorizontal, Star } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useCreateViewMutation,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateTaskMutation,
  useAllWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
} from '@/api/queries'
import type { TaskResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useTaskHotkeys, type TaskShortcut } from '@/composables/useHotkeys'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import TaskQuickActionModal from '@/modules/tasks/TaskQuickActionModal.vue'
import TaskRow from '@/modules/tasks/TaskRow.vue'
import {
  buildSavedViewConfig,
  DEFAULT_TASK_FILTERS,
  filterTasks,
  groupTasks,
  PRIORITY_META,
  PRIORITY_ORDER,
  type TaskFilterState,
  type TaskGroupBy,
} from '@/modules/tasks/taskGrouping'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const router = useRouter()
const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')

const session = useOwnerSessionStore()
const assignedToMe = ref(false)
const tasksQuery = useTasksQuery(workspaceId, () => ({
  includeInbox: false,
  assigneeUserId: assignedToMe.value ? session.user?.id : undefined,
}))
const statusesQuery = useAllWorkflowStatusesQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const graphQuery = useWorkspaceGraphQuery(workspaceId)

const updateTask = useUpdateTaskMutation()
const createView = useCreateViewMutation()

const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const nodeColorMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n.defaultColorKey])))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))

const filters = reactive<TaskFilterState>({ ...DEFAULT_TASK_FILTERS })
const groupBy = ref<TaskGroupBy>('status')
const filtersOpen = ref(false)
const quickCreateOpen = ref(false)
const collapsedGroups = ref<Record<string, boolean>>({})

const filteredTasks = computed(() => filterTasks((tasksQuery.data.value ?? []).filter(task => !assignedToMe.value || task.assigneeUserId === session.user?.id), filters))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, groupBy.value, statuses.value, nodeColorMap.value, nodeNameMap.value),
)

const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = useTaskPanel()
const quickAction = ref<TaskShortcut | null>(null)

// Save as View modal
const saveModalOpen = ref(false)
const viewNameDraft = ref('')
const saveError = ref('')

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

useTaskHotkeys((action) => {
  if (readOnly.value || !selectedTask.value) return false
  quickAction.value = action
  return true
})

const activeFilterCount = computed(() => {
  let count = 0
  if (filters.statusId) count++
  if (filters.priority) count++
  if (filters.onlyUnblocked) count++
  if (filters.dueFilter !== 'all') count++
  if (filters.showArchived) count++
  return count
})

function handleSelectTask(task: TaskResponse) {
  selectedTaskId.value = task.id
  drawerTaskId.value = task.id
}

async function handleToggleDone(task: TaskResponse) {
  if (readOnly.value) return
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

function toggleGroup(key: string) {
  collapsedGroups.value = { ...collapsedGroups.value, [key]: !collapsedGroups.value[key] }
}

function openSaveViewModal() {
  viewNameDraft.value = ''
  saveError.value = ''
  saveModalOpen.value = true
}

async function submitSaveView() {
  const name = viewNameDraft.value.trim()
  if (!name || !workspaceId.value || createView.isPending.value) return
  saveError.value = ''
  try {
    const { filterConfig, displayConfig } = buildSavedViewConfig(filters, groupBy.value)
    const created = await createView.mutateAsync({
      workspaceId: workspaceId.value,
      args: [{ name, filterConfig, displayConfig }],
    })
    saveModalOpen.value = false
    store.pushToast(`已保存视图「${created.name}」`, 'success')
    void router.push({ name: 'saved-view', params: { viewId: created.id } })
  } catch (err) {
    saveError.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <div class="node-workspace">
    <div class="node-workspace-main">
      <!-- Compact Toolbar (Zero table headers) -->
      <div class="view-toolbar">
        <div class="flex gap-1" aria-label="负责人筛选">
          <button type="button" class="wb-button rounded-full!" :class="{ 'wb-outlined': !assignedToMe }"
            :aria-pressed="!assignedToMe" @click="assignedToMe = false">全部任务</button>
          <button type="button" class="wb-button rounded-full!" :class="{ 'wb-outlined': assignedToMe }"
            :aria-pressed="assignedToMe" :disabled="!session.user" @click="assignedToMe = true">指派给我</button>
        </div>
        <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">
          {{ filteredTasks.length }} 项任务
        </span>

        <div class="ml-auto flex flex-wrap items-center gap-1.5">
          <button
            type="button"
            class="wb-button"
            :aria-expanded="filtersOpen"
            @click="filtersOpen = !filtersOpen"
          >
            <SlidersHorizontal class="size-3.5" />
            筛选
            <span v-if="activeFilterCount" class="font-mono text-[11px] tabular-nums">({{ activeFilterCount }})</span>
          </button>

          <div class="wb-button cursor-pointer gap-1.5" aria-label="分组 Grouping">
            <Layers class="size-3.5 shrink-0" />
            <ChoiceMenu v-model="groupBy" label="分组方式" :options="[{value:'status',label:'按状态分组'},{value:'node',label:'按板块分组'},{value:'priority',label:'按优先级分组'}]"  />
          </div>

          <button v-if="!readOnly" type="button" class="wb-button wb-outlined" :aria-expanded="quickCreateOpen" @click="quickCreateOpen = !quickCreateOpen">＋ 新建任务</button>
          <button v-if="!readOnly && !assignedToMe" type="button" class="wb-button" @click="openSaveViewModal">
            <Star class="size-3.5" /> 保存为视图
          </button>
        </div>
      </div>

      <!-- Filter Strip -->
      <QuickTaskForm v-if="quickCreateOpen && !readOnly" :key="workspaceId" :workspace-id="workspaceId" :nodes="flatNodes"
        @cancel="quickCreateOpen = false" @created="(id) => { quickCreateOpen = false; drawerTaskId = id }" />
      <div v-if="filtersOpen" class="filter-strip">
        <ChoiceMenu v-model="filters.statusId" label="按状态筛选" :options="[{value:'',label:'全部状态'},...statuses.map((st) => ({value:st.id,label:st.name}))]"  />

        <ChoiceMenu v-model="filters.priority" label="按优先级筛选" :options="[{value:'',label:'全部优先级'},...PRIORITY_ORDER.map((value) => ({value,label:PRIORITY_META[value].label}))]"  />

        <ChoiceMenu v-model="filters.dueFilter" label="按截止时间筛选" :options="[{value:'all',label:'全部截止时间'},{value:'overdue',label:'已逾期'},{value:'today',label:'今天到期'},{value:'week',label:'本周内（7天）'},{value:'none',label:'无截止日'}]"  />

        <label class="filter-check">
          <input v-model="filters.onlyUnblocked" type="checkbox" />
          <span>仅未阻塞</span>
        </label>

        <label class="filter-check">
          <input v-model="filters.showArchived" type="checkbox" />
          <span>显示已归档</span>
        </label>

        <button
          v-if="activeFilterCount"
          type="button"
          class="wb-button ml-auto"
          @click="Object.assign(filters, DEFAULT_TASK_FILTERS)"
        >
          重置
        </button>
      </div>

      <!-- Grouped Compact Rows -->
      <div class="min-h-0 flex-1 overflow-auto">
        <p v-if="tasksQuery.isLoading.value" role="status" class="p-6 text-xs text-[var(--text-muted)]">
          正在加载任务…
        </p>
        <div v-else-if="tasksQuery.isError.value" role="alert" class="p-6 flex items-center gap-2">
          <span class="wb-error text-xs">{{ normalizeApiError(tasksQuery.error.value).message }}</span>
          <button type="button" class="wb-button" @click="tasksQuery.refetch()">重试</button>
        </div>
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
                :show-node-pill="true"
                :show-priority="true"
                :node-color-key="task.nodeId ? nodeColorMap.get(task.nodeId) : undefined"
                :node-label="task.nodeId ? nodeNameMap.get(task.nodeId) : null"
                @select="handleSelectTask"
                :read-only="readOnly"
                @toggle-done="handleToggleDone"
                @open-node="(id) => router.push({ name: 'node', params: { nodeId: id } })"
              />
            </div>
          </section>
        </div>
      </div>

    </div>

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

    <BaseModal :open="saveModalOpen" :busy="createView.isPending.value" title="保存为自定义视图" @close="saveModalOpen = false">
      <form class="grid gap-3" @submit.prevent="submitSaveView">
        <input
          v-model="viewNameDraft"
          class="wb-field w-full"
          maxlength="80"
          required
          autofocus
          placeholder="例如：本周高优未阻塞"
          aria-label="视图名称"
        />
        <p class="text-xs text-[var(--text-muted)]">保存后将立即出现在左侧栏「视图」下，随时可切换分组或更新配置。</p>
        <p v-if="saveError" class="wb-error text-xs" role="alert">{{ saveError }}</p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" @click="saveModalOpen = false">取消</button>
          <button type="submit" class="wb-button wb-primary" :disabled="!viewNameDraft.trim() || createView.isPending.value">
            保存视图
          </button>
        </div>
      </form>
    </BaseModal>
  </div>
</template>
