<script setup lang="ts">
import { computed } from 'vue'
import { Box, Check, ChevronRight } from 'lucide-vue-next'
import type { GraphColorKey, TaskResponse, WorkflowStatusResponse } from '@/api/types'
import { formatDueDate, graphColorVar, PRIORITY_META } from './taskGrouping'

const props = defineProps<{
  readOnly?: boolean
  task: TaskResponse
  status?: WorkflowStatusResponse
  selected?: boolean
  showNodePill?: boolean
  showPriority?: boolean
  nodeColorKey?: GraphColorKey
  nodeLabel?: string | null
  busy?: boolean
}>()

const emit = defineEmits<{
  select: [task: TaskResponse]
  toggleDone: [task: TaskResponse]
  openNode: [nodeId: string]
}>()

const isDone = computed(() => props.status?.category === 'done')
const due = computed(() => formatDueDate(props.task.dueDate))
const priorityInfo = computed(() => PRIORITY_META[props.task.priority])
const nodeColor = computed(() => graphColorVar(props.nodeColorKey))
const resolvedNodeLabel = computed(() => props.nodeLabel ?? props.task.nodeName ?? null)
</script>

<template>
  <div
    class="task-row"
    :class="{ 'is-selected': selected, 'is-done': isDone, 'is-archived': Boolean(task.archivedAt) }"
    @click="emit('select', task)"
  >
    <button
      type="button"
      class="task-check"
      :class="{ 'is-checked': isDone }"
      :aria-label="isDone ? `恢复任务 ${task.title}` : `完成任务 ${task.title}`"
      :aria-pressed="isDone"
      :disabled="busy || readOnly"
      @click.stop="emit('toggleDone', task)"
    >
      <Check v-if="isDone" class="size-3" :stroke-width="2.5" />
    </button>

    <span class="task-key font-mono tabular-nums">{{ task.identifier }}</span>

    <button type="button" class="task-title truncate text-left" aria-haspopup="dialog" @click.stop="emit('select', task)">{{ task.title }}</button>

    <span v-if="task.archivedAt" class="task-meta-pill">已归档</span>

    <span v-if="task.isBlocked" class="blocked-pill" title="存在未完成的先修依赖">
      <span class="blocked-dot" aria-hidden="true" />
      Blocked
    </span>

    <div class="task-row-right">
      <button
        v-if="showNodePill && task.nodeId && resolvedNodeLabel"
        type="button"
        class="node-pill"
        :title="`打开板块：${resolvedNodeLabel}`"
        @click.stop="emit('openNode', task.nodeId)"
      >
        <Box class="size-3 shrink-0" :style="{ color: nodeColor }" />
        <span class="truncate">{{ resolvedNodeLabel }}</span>
      </button>

      <span
        v-if="showPriority"
        class="task-priority"
        :style="{ color: task.priority === 'none' ? 'var(--text-muted)' : priorityInfo.colorVar }"
      >
        {{ priorityInfo.shortLabel }}
      </span>

      <span
        class="task-due tabular-nums"
        :class="{ 'is-overdue': due.isOverdue && !isDone, 'is-today': due.isToday && !isDone }"
      >
        {{ due.label }}
      </span>

      <ChevronRight class="size-3.5 shrink-0 text-[var(--text-muted)]" aria-hidden="true" />
    </div>
  </div>
</template>
