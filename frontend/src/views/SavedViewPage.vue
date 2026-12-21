<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { computed, ref, watch } from 'vue'
import { ChevronDown, Columns3, List, Save, SlidersHorizontal, Trash2 } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useDeleteViewMutation,
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateTaskMutation,
  useUpdateViewMutation,
  useViewsQuery,
  useAllWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
} from '@/api/queries'
import type { TaskResponse, UUID } from '@/api/types'
import AnchoredPopover from '@/components/AnchoredPopover.vue'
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
  parseSavedViewConfig,
  summarizeFilterBadges,
  type TaskDisplayMode,
  type TaskGroupBy,
} from '@/modules/tasks/taskGrouping'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import SavedViewFields from '@/modules/workbench/SavedViewFields.vue'
import { iconCatalog, iconColorValue, parseIcon } from '@/modules/workbench/iconCatalog'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const viewId = computed(() => String(route.params.viewId ?? ''))

const viewsQuery = useViewsQuery(workspaceId)
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const statusesQuery = useAllWorkflowStatusesQuery(workspaceId)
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

const filters = ref({ ...DEFAULT_TASK_FILTERS })
const name = ref('')
const icon = ref<string | null>(null)
const viewIcon = computed(() => parseIcon(icon.value))
const mode = ref<TaskDisplayMode>('list')
const nodeParents = computed(() => new Map(flatNodes.value.map(node => [node.id, node.node.parentId])))
const groupBy = ref<TaskGroupBy>('node')
const collapsedGroups = ref<Record<string, boolean>>({})
const selectedTaskId = ref<UUID | null>(null)
const drawerTaskId = useTaskPanel()
const quickAction = ref<TaskShortcut | null>(null)
const confirmingDelete = ref(false)

watch(
  () => [currentView.value?.id, currentView.value?.updatedAt] as const,
  () => {
    const view = currentView.value
    if (!view) return
    const parsed = parseSavedViewConfig(view)
    filters.value = parsed.filters
    name.value = view.name
    icon.value = view.icon
    mode.value = parsed.displayMode
    collapsedGroups.value = {}
    groupBy.value = parsed.groupBy
    confirmingDelete.value = false
  },
  { immediate: true },
)

const isDirty = computed(() => {
  if (!currentView.value) return false
  const initial = parseSavedViewConfig(currentView.value)
  return currentView.value.name !== name.value.trim() || currentView.value.icon !== icon.value ||
    JSON.stringify(buildSavedViewConfig(initial.filters, initial.groupBy, initial.displayMode)) !==
      JSON.stringify(buildSavedViewConfig(filters.value, groupBy.value, mode.value))
})

const filterBadges = computed(() => [
  ...(filters.value.nodeId ? [nodeNameMap.value.get(filters.value.nodeId) ?? '板块不可用'] : []),
  ...(filters.value.nodeId && filters.value.includeSubtree ? ['含子板块'] : []),
  ...summarizeFilterBadges(filters.value, statuses.value),
])
const filteredTasks = computed(() => filterTasks(tasksQuery.data.value ?? [], filters.value, undefined, nodeParents.value))
const groupedTasks = computed(() =>
  groupTasks(filteredTasks.value, groupBy.value, statuses.value, nodeColorMap.value, nodeNameMap.value, mode.value === 'board', mode.value),
)

const selectedTask = computed(
  () => filteredTasks.value.find((t) => t.id === selectedTaskId.value) ?? null,
)

useTaskHotkeys((action) => {
  if (readOnly.value) return false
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
  if (!view || !workspaceId.value || !name.value.trim() || updateView.isPending.value) return
  try {
    const { filterConfig, displayConfig } = buildSavedViewConfig(filters.value, groupBy.value, mode.value)
    await updateView.mutateAsync({
      workspaceId: workspaceId.value,
      args: [view.id, { name: name.value.trim(), icon: icon.value ?? '', filterConfig, displayConfig }],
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
    <div v-else-if="viewsQuery.isError.value" class="wb-empty">
      <p role="alert">{{ normalizeApiError(viewsQuery.error.value).message }}</p>
      <button class="wb-button" type="button" @click="viewsQuery.refetch()">重试</button>
    </div>
    <div v-else-if="!currentView" class="wb-empty">
      <p class="text-[var(--text-secondary)]">未找到该自定义视图，可能已被删除。</p>
      <RouterLink to="/my-tasks" class="wb-button wb-primary">前往我的任务</RouterLink>
    </div>
    <template v-else>
      <div class="node-workspace-main">
        <div class="view-toolbar">
          <h1 class="flex min-w-0 items-center gap-2 text-sm font-semibold">
            <component :is="iconCatalog[viewIcon.iconKey]" class="size-4 shrink-0" :style="{ color: iconColorValue(viewIcon.colorKey) }" />
            <span class="truncate">{{ currentView.name }}</span>
          </h1>

          <div v-if="filterBadges.length" class="flex flex-wrap items-center gap-1.5">
            <span v-for="badge in filterBadges" :key="badge" class="wb-badge text-[11px]! py-0.5!">
              {{ badge }}
            </span>
          </div>

          <div class="ml-auto flex flex-wrap items-center gap-1.5">
            <div class="segmented-toggle" role="group" aria-label="展示形态">
              <button type="button" :aria-pressed="mode === 'list'" @click="mode = 'list'"><List class="size-3.5" /> 列表</button>
              <button type="button" :aria-pressed="mode === 'board'" @click="mode = 'board'"><Columns3 class="size-3.5" /> 看板</button>
            </div>
            <AnchoredPopover v-if="!readOnly" label="编辑视图" :width="440" :max-height="480" role="dialog" trigger-class="wb-button">
              <template #trigger>
                <SlidersHorizontal class="size-3.5" aria-hidden="true" />
                <span>筛选与配置</span>
                <span
                  v-if="filterBadges.length"
                  class="rounded-full bg-[var(--accent)] px-1.5 py-0.2 font-mono text-[10px] text-white"
                >
                  {{ filterBadges.length }}
                </span>
              </template>
              <template #default="{ close }">
                <form id="edit-saved-view" class="space-y-3 p-2" @submit.prevent="handleSaveConfig(); close(true)">
                  <SavedViewFields
                    v-model:name="name"
                    v-model:icon="icon"
                    v-model:filters="filters"
                    v-model:group-by="groupBy"
                    v-model:mode="mode"
                    :nodes="flatNodes"
                    :statuses="statuses"
                  />
                  <div class="flex justify-end gap-2 border-t border-[var(--border-subtle)] pt-2">
                    <button type="button" class="wb-button" @click="close(true)">收起</button>
                    <button
                      type="submit"
                      class="wb-button wb-primary"
                      :disabled="!isDirty || !name.trim() || updateView.isPending.value"
                    >
                      <Save class="size-3.5" /> 保存视图
                    </button>
                  </div>
                </form>
              </template>
            </AnchoredPopover>
            <button v-if="!readOnly" type="submit" form="edit-saved-view" class="wb-button wb-primary"
              :disabled="!isDirty || !name.trim() || updateView.isPending.value"><Save class="size-3.5" /> 保存视图</button>

            <button
              type="button"
              class="wb-icon"
              aria-label="删除自定义视图"
              title="删除自定义视图"
              v-if="!readOnly" @click="confirmingDelete = true"
            >
              <Trash2 class="size-3.5" />
            </button>
          </div>
        </div>

        <!-- Grouped Task Rows -->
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
          <div v-else-if="tasksQuery.isError.value || (filters.includeSubtree && filters.nodeId && treeQuery.isError.value)" class="wb-empty">
            <p role="alert">无法加载视图中的任务或所属板块。</p>
            <button type="button" class="wb-button" @click="tasksQuery.refetch(); treeQuery.refetch()">重试</button>
          </div>
          <div v-else-if="!groupedTasks.length" class="p-8 text-center text-xs text-[var(--text-muted)]">
            当前视图条件下暂无匹配任务
          </div>
          <div v-else-if="mode === 'board'" class="kanban-board los-saved-board">
            <section v-for="group in groupedTasks" :key="group.key" class="kanban-col">
              <h2 class="kanban-col-head">
                <span class="status-dot" :style="{ backgroundColor: group.colorVar }" />
                {{ group.label }} <span class="los-muted font-mono">{{ group.count }}</span>
              </h2>
              <div class="kanban-col-body">
                <button v-for="task in group.tasks" :key="task.id" type="button" class="kanban-card los-saved-card"
                  :class="{ 'is-selected': selectedTaskId === task.id }" @click="handleSelectTask(task)">
                  <span class="los-muted font-mono">{{ task.identifier }}</span>
                  <span class="line-clamp-2 font-medium">{{ task.title }}</span>
                  <span v-if="task.isBlocked" class="los-muted">受阻塞</span>
                </button>
              </div>
            </section>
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

      <BaseModal
        :open="confirmingDelete"
        :busy="deleteView.isPending.value"
        size="sm"
        title="删除自定义视图"
        @close="confirmingDelete = false"
      >
        <div class="space-y-4 text-xs">
          <p class="leading-relaxed text-[var(--text-secondary)]">
            确定删除自定义视图「<strong class="text-[var(--text-primary)]">{{ currentView.name }}</strong>」吗？
            <span class="mt-1 block text-[var(--text-muted)]">仅移除视图筛选配置，不会删除任何任务或知识板块。</span>
          </p>
          <div class="flex justify-end gap-2">
            <button type="button" class="wb-button" :disabled="deleteView.isPending.value" @click="confirmingDelete = false">
              取消
            </button>
            <button
              type="button"
              class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
              :disabled="deleteView.isPending.value"
              @click="handleDeleteView"
            >
              {{ deleteView.isPending.value ? '删除中…' : '确认删除' }}
            </button>
          </div>
        </div>
      </BaseModal>
    </template>
  </div>
</template>
