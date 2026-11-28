<script setup lang="ts">
import { computed, ref } from 'vue'
import { Crosshair, Loader2, Plus, X } from 'lucide-vue-next'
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
  formatCompletionRate,
  GRAPH_SEMANTIC_DISCLAIMER,
  type AdapterGraphNode,
} from './semantics'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaceId: UUID
  node: AdapterGraphNode
  isFocused: boolean
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'toggle-focus', nodeId: UUID | null): void
}>()

const store = useWorkbenchStore()

const statusesQuery = useWorkflowStatusesQuery(() => props.workspaceId)
const tasksQuery = useTasksQuery(
  () => props.workspaceId,
  () => ({ nodeId: props.node.id }),
)
const createTaskMutation = useCreateTaskMutation()
const updateTaskMutation = useUpdateTaskMutation()

const newTaskTitle = ref('')

const statuses = computed(() => statusesQuery.data.value ?? [])
const tasks = computed(() => tasksQuery.data.value ?? [])
const topLevelTasks = computed(() => tasks.value.filter((t) => !t.parentTaskId))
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
  if (task.statusId === statusId) return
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
    class="flex h-full w-80 shrink-0 flex-col border-l border-[var(--border-subtle)] bg-[var(--bg-surface)]"
    aria-label="知识板块详情"
  >
    <!-- Header -->
    <div class="flex items-start justify-between gap-2 border-b border-[var(--border-subtle)] p-3.5">
      <div class="min-w-0">
        <div class="flex items-center gap-1.5">
          <h2 class="truncate text-sm font-semibold text-[var(--text-primary)]">
            {{ node.label }}
          </h2>
        </div>
        <div class="mt-1.5 flex items-center gap-2">
          <StatusBadge :color-key="node.colorKey" compact />
          <span class="text-[11px] text-[var(--text-muted)]">层级 L{{ node.depth }}</span>
        </div>
      </div>

      <button
        type="button"
        class="flex h-6 w-6 shrink-0 items-center justify-center rounded-md text-[var(--text-muted)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        aria-label="关闭板块详情"
        @click="emit('close')"
      >
        <X class="h-4 w-4" />
      </button>
    </div>

    <!-- Subtree Stats Summary -->
    <div class="border-b border-[var(--border-subtle)] p-3.5 space-y-2.5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-semibold uppercase tracking-wider text-[var(--text-muted)]">
          子树聚合统计
        </span>
        <button
          type="button"
          class="inline-flex items-center gap-1 rounded-md border border-[var(--border-subtle)] px-2 py-0.5 text-[11px] font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
          @click="emit('toggle-focus', isFocused ? null : node.id)"
        >
          <Crosshair class="h-3 w-3" />
          <span>{{ isFocused ? '退出 Focus' : 'Focus 子树' }}</span>
        </button>
      </div>

      <div class="grid grid-cols-2 gap-2">
        <div class="rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-2">
          <div class="text-[11px] text-[var(--text-muted)]">有效主任务数</div>
          <div class="tabular-nums mt-0.5 font-mono text-base font-semibold text-[var(--text-primary)]">
            {{ node.effectiveTaskCount }}
          </div>
        </div>
        <div class="rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-2">
          <div class="text-[11px] text-[var(--text-muted)]">任务完成率</div>
          <div class="tabular-nums mt-0.5 font-mono text-base font-semibold text-[var(--text-primary)]">
            {{ formatCompletionRate(node.completionRate) }}
          </div>
        </div>
      </div>

      <div class="grid grid-cols-5 gap-1 text-center text-[11px] tabular-nums">
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="font-mono font-medium text-[var(--status-blue)]">{{ node.inProgressCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">进行</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="font-mono font-medium text-[var(--status-yellow)]">{{ node.reviewCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">验收</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="font-mono font-medium text-[var(--status-green)]">{{ node.doneCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">完成</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="font-mono font-medium text-[var(--text-secondary)]">{{ node.todoCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">待办</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="font-mono font-medium text-[var(--text-muted)]">{{ node.backlogCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">Backlog</div>
        </div>
      </div>

      <p class="text-[10px] leading-relaxed text-[var(--text-muted)]">
        {{ GRAPH_SEMANTIC_DISCLAIMER }}
      </p>
    </div>

    <!-- Direct Node Tasks -->
    <div class="flex min-h-0 flex-1 flex-col p-3.5">
      <div class="flex items-center justify-between">
        <span class="text-[11px] font-semibold uppercase tracking-wider text-[var(--text-muted)]">
          当前板块任务 ({{ topLevelTasks.length }})
        </span>
      </div>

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
          class="flex h-7 w-7 shrink-0 items-center justify-center rounded-md bg-[var(--accent)] text-white hover:opacity-90 disabled:opacity-40"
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

        <div
          v-else-if="topLevelTasks.length === 0"
          class="rounded-lg border border-dashed border-[var(--border-subtle)] p-4 text-center text-xs text-[var(--text-muted)]"
        >
          该板块下暂无直接挂靠任务
        </div>

        <div
          v-for="task in topLevelTasks"
          :key="task.id"
          class="rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-2 text-xs"
        >
          <div class="flex items-start justify-between gap-2">
            <span class="font-medium text-[var(--text-primary)] leading-snug">
              {{ task.title }}
            </span>
          </div>

          <div class="mt-1.5 flex items-center justify-between gap-2">
            <select
              :value="task.statusId"
              aria-label="切换任务状态"
              class="rounded border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-1.5 py-0.5 text-[11px] text-[var(--text-secondary)]"
              @change="handleStatusChange(task, ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="st in statuses" :key="st.id" :value="st.id">
                {{ st.name }}
              </option>
            </select>
            <span class="font-mono text-[10px] text-[var(--text-muted)]">v{{ task.version }}</span>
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
              <select
                :value="sub.statusId"
                aria-label="切换子任务状态"
                class="rounded border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-1 py-0.5 text-[10px] text-[var(--text-secondary)]"
                @change="handleStatusChange(sub, ($event.target as HTMLSelectElement).value)"
              >
                <option v-for="st in statuses" :key="st.id" :value="st.id">
                  {{ st.name }}
                </option>
              </select>
            </div>
          </div>
        </div>
      </div>
    </div>
  </aside>
</template>
