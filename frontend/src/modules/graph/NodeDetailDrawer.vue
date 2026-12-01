<script setup lang="ts">
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { computed, ref } from 'vue'
import { ArrowUpRight, BookOpen, ChevronRight, Crosshair, ListChecks, Loader2, Pin, Plus, X } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCreateTaskMutation,
  useTasksQuery,
  useUpdateTaskMutation,
  useWorkflowStatusesQuery,
} from '@/api/queries'
import type { TaskResponse, UUID } from '@/api/types'
import StatusBadge from '@/components/StatusBadge.vue'
import {
  type AdapterGraphNode,
} from './semantics'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaceId: UUID
  node: AdapterGraphNode
  pathLabel?: string
  description?: string | null
  children: { id: UUID; name: string }[]
  pinBusy?: boolean
  focused?: boolean
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'toggle-pin'): void
  (e: 'focus-node', id: UUID | null): void
}>()

const isPinned = computed(
  () => typeof props.node.pinnedX === 'number' && typeof props.node.pinnedY === 'number',
)

const store = useWorkbenchStore()

const statusesQuery = useWorkflowStatusesQuery(() => props.workspaceId)
const tasksQuery = useTasksQuery(
  () => props.workspaceId,
  () => ({ nodeId: props.node.id, includeSubtree: true }),
)
const createTaskMutation = useCreateTaskMutation()
const updateTaskMutation = useUpdateTaskMutation()

const newTaskTitle = ref('')
const tasksOpen = ref(false)
const progress = computed(() => [
  { key: 'green', count: props.node.doneCount, title: '已完成' },
  { key: 'blue', count: props.node.inProgressCount, title: '进行中' },
  { key: 'yellow', count: props.node.reviewCount, title: '待验收' },
  { key: 'gray', count: props.node.todoCount + props.node.backlogCount, title: '待办与待整理' },
].filter((part) => part.count > 0))

const statuses = computed(() => statusesQuery.data.value ?? [])
const tasks = computed(() => tasksQuery.data.value ?? [])
const topLevelTasks = computed(() => tasks.value.filter((t) => t.nodeId === props.node.id && !t.parentTaskId))
const statusOptions = computed(() => statuses.value.map(({ id, name }) => ({ value: id, label: name })))
const nextTask = computed(() => {
  const inProgress = new Set(statuses.value.filter((status) => status.category === 'in_progress').map((status) => status.id))
  const running = tasks.value.filter((task) =>
    task.nodeId && !task.parentTaskId && !task.archivedAt && !task.deletedAt && inProgress.has(task.statusId),
  )
  return running.find((task) => task.nodeId === props.node.id && !task.isBlocked) ??
    running.find((task) => !task.isBlocked) ?? running[0]
})
const subtasksByParent = computed(() => {
  const map = new Map<UUID, TaskResponse[]>()
  for (const t of tasks.value) {
    if (!t.parentTaskId) continue
    const list = map.get(t.parentTaskId)
    if (list) list.push(t)
    else map.set(t.parentTaskId, [t])
  }
  return map
})

async function handleCreateTask() {
  const title = newTaskTitle.value.trim()
  if (!title || createTaskMutation.isPending.value) return
  try {
    await createTaskMutation.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        title,
        nodeId: props.node.id,
      },
    })
    newTaskTitle.value = ''
    store.pushToast(`已在「${props.node.label}」下新建任务`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleStatusChange(task: TaskResponse, statusId: UUID) {
  if (task.statusId === statusId || updateTaskMutation.isPending.value) return
  try {
    await updateTaskMutation.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: task.id,
      payload: {
        statusId,
        version: task.version,
      },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <aside
    class="graph-drawer wb-drawer h-full shrink-0 overflow-auto border-l border-[var(--border-subtle)] bg-[var(--bg-surface)] p-[22px]"
    aria-label="知识板块详情"
  >
    <div class="flex items-center justify-between gap-2 text-xs text-[var(--text-muted)]">
      <span class="min-w-0 truncate">{{ pathLabel ?? '知识板块' }}</span>
      <div class="flex items-center gap-1">
        <button
          type="button"
          class="wb-icon"
          :class="{ 'wb-outlined text-[var(--text-primary)]!': isPinned }"
          :aria-pressed="isPinned"
          :aria-label="isPinned ? '取消固定节点坐标' : '固定节点坐标'"
          :title="isPinned ? '已固定坐标（点击恢复自动布局）' : '固定当前节点坐标'"
          :disabled="pinBusy"
          @click="emit('toggle-pin')"
        >
          <Pin class="size-3.5" :class="{ 'fill-current': isPinned }" />
        </button>
        <button type="button" class="wb-icon" aria-label="关闭板块详情" @click="emit('close')">
          <X class="size-4" />
        </button>
      </div>
    </div>
    <h2 class="mt-2 break-words text-[22px] font-semibold">{{ node.label }}</h2>
    <p v-if="description" class="mt-2 whitespace-pre-wrap break-words text-sm text-[var(--text-secondary)]">{{ description }}</p>

    <section class="drawer-section">
      <h3 class="text-base font-semibold">任务进度</h3>
      <div class="my-3 flex flex-wrap items-center gap-2">
        <span class="tabular-nums text-sm text-[var(--text-secondary)]">{{ node.doneCount }} / {{ node.effectiveTaskCount }} 已完成</span>
        <StatusBadge :color-key="node.colorKey" compact />
      </div>
      <div v-if="progress.length" class="flex h-[7px] gap-0.5 overflow-hidden rounded" :aria-label="progress.map((part) => part.title + ' ' + part.count).join('，')" role="img">
        <span v-for="part in progress" :key="part.key" class="rounded" :style="{ flex: part.count, background: `var(--status-${part.key})` }" :title="part.title + ' ' + part.count" />
      </div>
    </section>

    <section v-if="nextTask && nextTask.nodeId" class="drawer-section next-task">
      <h3>继续推进 <span>· 当前进行中任务</span></h3>
      <RouterLink class="next-task-link"
        :to="{ name: 'node', params: { nodeId: nextTask.nodeId }, query: { tab: 'tasks' } }">
        <span>{{ nextTask.title }}</span><ArrowUpRight class="size-3.5 shrink-0" />
      </RouterLink>
      <div class="flex items-center justify-between gap-2">
        <span class="text-xs text-[var(--text-muted)]">{{ nextTask.identifier }}</span>
        <ChoiceMenu :model-value="nextTask.statusId" label="切换进行中任务状态" :options="statusOptions" :disabled="updateTaskMutation.isPending.value"
          @update:model-value="handleStatusChange(nextTask, $event)" />
      </div>
    </section>

    <section v-if="children.length" class="drawer-section">
      <h3 class="mb-1 text-base font-semibold">子板块</h3>
      <ul>
        <li v-for="child in children" :key="child.id">
          <RouterLink class="wb-row" :to="{ name: 'node', params: { nodeId: child.id } }">
            <BookOpen class="size-3.5 shrink-0" />
            <span class="min-w-0 flex-1 truncate">{{ child.name }}</span>
            <ChevronRight class="size-3.5 shrink-0" />
          </RouterLink>
        </li>
      </ul>
    </section>

    <div class="drawer-actions flex flex-wrap gap-2">
      <RouterLink class="wb-button wb-outlined" :to="{ name: 'node', params: { nodeId: node.id } }">
        <ArrowUpRight class="size-4" /> 进入板块概览
      </RouterLink>
      <RouterLink class="wb-button" :to="{ name: 'node', params: { nodeId: node.id }, query: { tab: 'tasks' } }">
        <ListChecks class="size-4" /> 查看全部任务
      </RouterLink>
      <button type="button" class="wb-button" :aria-pressed="focused" @click="emit('focus-node', focused ? null : node.id)">
        <Crosshair class="size-4" /> {{ focused ? '退出子树聚焦' : '聚焦此子树' }}
      </button>
      <button type="button" class="wb-button" :aria-expanded="tasksOpen" @click="tasksOpen = !tasksOpen">
        {{ tasksOpen ? '收起预览' : '快速任务' }}
      </button>
    </div>

    <section v-if="tasksOpen" class="drawer-section">
      <h3 class="font-semibold">当前板块任务 <span class="tabular-nums">{{ topLevelTasks.length }}</span></h3>
      <form class="mt-2 flex items-center gap-1.5" @submit.prevent="handleCreateTask">
        <input
          v-model="newTaskTitle"
          type="text"
          maxlength="300"
          placeholder="新建任务并回车…"
          aria-label="在当前板块新建任务"
          class="min-w-0 flex-1 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] px-2.5 py-1 text-xs text-[var(--text-primary)] placeholder:text-[var(--text-muted)]"
        />
        <button
          type="submit"
          :disabled="!newTaskTitle.trim() || createTaskMutation.isPending.value"
          class="wb-icon wb-primary"
          aria-label="添加任务"
        >
          <Loader2 v-if="createTaskMutation.isPending.value" class="h-3.5 w-3.5 animate-spin" />
          <Plus v-else class="h-3.5 w-3.5" />
        </button>
      </form>

      <div class="mt-3 flex-1 space-y-1.5 overflow-y-auto">
        <div
          v-if="tasksQuery.isLoading.value"
          class="flex items-center gap-2 py-4 text-xs text-[var(--text-muted)]"
        >
          <Loader2 class="h-3.5 w-3.5 animate-spin" />
          <span>加载任务…</span>
        </div>

        <p v-else-if="tasksQuery.isError.value" role="alert" class="wb-error">
          任务加载失败 <button type="button" class="wb-button" @click="tasksQuery.refetch()">重试</button>
        </p>
        <div
          v-else-if="topLevelTasks.length === 0"
          class="rounded-lg border border-dashed border-[var(--border-subtle)] p-4 text-center text-xs text-[var(--text-muted)]"
        >
          该板块下暂无直接挂靠任务
        </div>

        <div
          v-for="task in topLevelTasks"
          :key="task.id"
          class="border-t border-[var(--border-subtle)] px-1 py-2 text-xs hover:bg-[var(--bg-surface-hover)]"
        >
          <div class="flex items-start justify-between gap-2">
            <span class="font-medium text-[var(--text-primary)] leading-snug">
              {{ task.title }}
            </span>
          </div>

          <div class="mt-1.5 flex items-center justify-between gap-2">
            <ChoiceMenu :model-value="task.statusId" label="切换任务状态" :options="statusOptions" @update:model-value="handleStatusChange(task, $event)" />
            <span class="font-mono text-[10px] text-[var(--text-muted)]">{{ task.identifier }}</span>
          </div>

          <!-- Single-level Subtasks -->
          <div
            v-if="subtasksByParent.get(task.id)?.length"
            class="mt-2 space-y-1 border-t border-[var(--border-subtle)] pt-1.5 pl-2"
          >
            <div
              v-for="sub in subtasksByParent.get(task.id)"
              :key="sub.id"
              class="flex items-center justify-between gap-1.5 text-[11px] text-[var(--text-secondary)]"
            >
              <span class="truncate">↳ {{ sub.title }}</span>
              <ChoiceMenu :model-value="sub.statusId" label="切换任务状态" :options="statusOptions" @update:model-value="handleStatusChange(sub, $event)" />
            </div>
          </div>
        </div>
      </div>
    </section>
  </aside>
</template>


<style scoped>
.drawer-section, .drawer-actions { margin-top: 16px; }
.drawer-section { padding: 12px; border: 1px solid var(--border-subtle); border-radius: 11px; background: var(--bg-surface-subtle); }
.next-task h3 { font-size: 12px; font-weight: 600; }
.next-task h3 span { color: var(--text-muted); font-weight: 400; }
.next-task-link { display: flex; justify-content: space-between; align-items: start; gap: 6px; margin: 7px 0; font-size: 14px; font-weight: 500; overflow-wrap: anywhere; }
.next-task-link:hover { color: var(--accent); }
</style>
