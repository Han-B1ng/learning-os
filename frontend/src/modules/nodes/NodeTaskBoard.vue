<script setup lang="ts">
import { computed, ref } from 'vue'
import type { TaskResponse, UUID, WorkflowStatusResponse } from '@/api/types'
import {
  formatDueDate,
  PRIORITY_META,
  sortStatusesForDisplay,
  statusCategoryColorVar,
} from '@/modules/tasks/taskGrouping'

const props = defineProps<{
  tasks: TaskResponse[]
  statuses: WorkflowStatusResponse[]
  selectedTaskId: UUID | null
}>()

const emit = defineEmits<{
  select: [task: TaskResponse]
  moveStatus: [task: TaskResponse, statusId: UUID]
}>()

const draggingTaskId = ref<UUID | null>(null)
const dragOverStatusId = ref<UUID | null>(null)

const columns = computed(() => {
  const ordered = sortStatusesForDisplay(props.statuses, 'board')
  const map = new Map<UUID, TaskResponse[]>()
  for (const st of ordered) map.set(st.id, [])
  for (const task of props.tasks) {
    map.get(task.statusId)?.push(task)
  }
  return ordered.map((status) => ({
    status,
    tasks: map.get(status.id) ?? [],
  }))
})

function onDragStart(task: TaskResponse, event: DragEvent) {
  draggingTaskId.value = task.id
  event.dataTransfer?.setData('text/plain', task.id)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
}

function onDragOver(statusId: UUID, event: DragEvent) {
  event.preventDefault()
  dragOverStatusId.value = statusId
}

function onDragLeave(statusId: UUID) {
  if (dragOverStatusId.value === statusId) {
    dragOverStatusId.value = null
  }
}

function onDrop(statusId: UUID, event: DragEvent) {
  event.preventDefault()
  const taskId = draggingTaskId.value ?? event.dataTransfer?.getData('text/plain')
  draggingTaskId.value = null
  dragOverStatusId.value = null
  if (!taskId) return
  const task = props.tasks.find((t) => t.id === taskId)
  if (task && task.statusId !== statusId) {
    emit('moveStatus', task, statusId)
  }
}

function onDragEnd() {
  draggingTaskId.value = null
  dragOverStatusId.value = null
}
</script>

<template>
  <div class="kanban-board" role="region" aria-label="任务看板">
    <section
      v-for="col in columns"
      :key="col.status.id"
      class="kanban-col"
      :class="{ 'is-drop-target': dragOverStatusId === col.status.id }"
      @dragover="onDragOver(col.status.id, $event)"
      @dragleave="onDragLeave(col.status.id)"
      @drop="onDrop(col.status.id, $event)"
    >
      <header class="kanban-col-head">
        <span class="status-dot" :style="{ backgroundColor: statusCategoryColorVar(col.status.category) }" />
        <span class="font-medium text-[var(--text-primary)]">{{ col.status.name }}</span>
        <span class="ml-1 font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ col.tasks.length }}</span>
      </header>

      <div class="kanban-col-body">
        <article
          v-for="task in col.tasks"
          :key="task.id"
          class="kanban-card"
          :class="{ 'is-selected': selectedTaskId === task.id }"
          draggable="true"
          @dragstart="onDragStart(task, $event)"
          @dragend="onDragEnd"
          @click="emit('select', task)"
        >
          <div class="flex items-center justify-between gap-2 text-[11px]">
            <span class="font-mono tabular-nums text-[var(--text-muted)]">{{ task.identifier }}</span>
            <span v-if="task.isBlocked" class="blocked-pill">
              <span class="blocked-dot" /> Blocked
            </span>
          </div>
          <p class="mt-1.5 line-clamp-2 text-[13px] leading-5 font-medium text-[var(--text-primary)]">
            {{ task.title }}
          </p>
          <div class="mt-2.5 flex items-center justify-between gap-2 text-[11px]">
            <span :style="{ color: PRIORITY_META[task.priority].colorVar }">
              {{ PRIORITY_META[task.priority].shortLabel }}
            </span>
            <span class="tabular-nums text-[var(--text-muted)]">{{ formatDueDate(task.dueDate).label }}</span>
          </div>
          <div class="mt-2 border-t border-[var(--border-subtle)] pt-1.5" @click.stop>
            <select
              :value="task.statusId"
              class="kanban-status-select"
              :aria-label="`流转 ${task.identifier} 状态`"
              @change="emit('moveStatus', task, ($event.target as HTMLSelectElement).value)"
            >
              <option v-for="st in statuses" :key="st.id" :value="st.id">{{ st.name }}</option>
            </select>
          </div>
        </article>
        <p v-if="!col.tasks.length" class="py-6 text-center text-xs text-[var(--text-muted)]">拖入任务</p>
      </div>
    </section>
  </div>
</template>
