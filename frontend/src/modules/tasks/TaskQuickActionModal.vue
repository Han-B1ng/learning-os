<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { normalizeApiError } from '@/api/client'
import { useOrganizeTaskMutation, useUpdateTaskMutation } from '@/api/queries'
import type { TaskPriority, TaskResponse, UUID, WorkflowStatusResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import type { TaskShortcut } from '@/composables/useHotkeys'
import { localFutureTime, snoozePresets } from '@/modules/inbox/snoozeTime'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'
import { PRIORITY_META, PRIORITY_ORDER, statusCategoryColorVar } from './taskGrouping'

const props = defineProps<{
  action: TaskShortcut | null
  task: TaskResponse | null
  statuses: WorkflowStatusResponse[]
  nodes: FlatTreeOption[]
}>()

const emit = defineEmits<{ close: [] }>()

const store = useWorkbenchStore()
const updateTask = useUpdateTaskMutation()
const organizeTask = useOrganizeTaskMutation()

const busy = computed(() => updateTask.isPending.value || organizeTask.isPending.value)
const error = ref('')
const customTime = ref('')
const customOpen = ref(false)
const presets = ref(snoozePresets())
const targetNodeId = ref<string>('')

const title = computed(() => {
  switch (props.action) {
    case 'status':
      return '更改任务状态'
    case 'priority':
      return '设置优先级'
    case 'organize':
      return '移动主归属板块'
    case 'snooze':
      return '暂缓任务'
    default:
      return ''
  }
})

const timeFormat = new Intl.DateTimeFormat('zh-CN', {
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

watch(
  () => [props.action, props.task?.id],
  () => {
    error.value = ''
    customTime.value = ''
    customOpen.value = false
    presets.value = snoozePresets()
    targetNodeId.value = props.task?.nodeId ?? ''
  },
)

async function pickStatus(statusId: UUID) {
  const task = props.task
  if (!task || busy.value) return
  if (task.statusId === statusId) {
    emit('close')
    return
  }
  error.value = ''
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { statusId, version: task.version },
    })
    emit('close')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}

async function pickPriority(priority: TaskPriority) {
  const task = props.task
  if (!task || busy.value) return
  if (task.priority === priority) {
    emit('close')
    return
  }
  error.value = ''
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { priority, version: task.version },
    })
    emit('close')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}

async function submitMoveNode() {
  const task = props.task
  if (!task || busy.value || !targetNodeId.value) return
  error.value = ''
  try {
    await organizeTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { nodeId: targetNodeId.value, version: task.version },
    })
    store.pushToast('已移动归属板块（子任务已同步）', 'success')
    emit('close')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}

async function submitSnooze(until: string | null) {
  const task = props.task
  if (!task || busy.value) return
  error.value = ''
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: {
        version: task.version,
        ...(until ? { snoozedUntil: until } : { clearSnooze: true }),
      },
    })
    store.pushToast(until ? '已暂缓任务' : '已取消暂缓', 'success')
    emit('close')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}

function submitCustomSnooze() {
  const time = localFutureTime(customTime.value)
  if (!time) {
    error.value = '请选择未来的时间。'
    return
  }
  void submitSnooze(time)
}
</script>

<template>
  <BaseModal
    :open="Boolean(action && task)"
    :busy="busy"
    :title="title"
    :subtitle="task ? `${task.identifier} · ${task.title}` : undefined"
    @close="emit('close')"
  >
    <div v-if="action === 'status'" class="grid gap-1">
      <button
        v-for="status in statuses"
        :key="status.id"
        type="button"
        class="wb-row w-full"
        :aria-pressed="task?.statusId === status.id"
        :disabled="busy"
        @click="pickStatus(status.id)"
      >
        <span class="status-dot" :style="{ backgroundColor: statusCategoryColorVar(status.category) }" />
        <span>{{ status.name }}</span>
      </button>
    </div>

    <div v-else-if="action === 'priority'" class="grid gap-1">
      <button
        v-for="priority in PRIORITY_ORDER"
        :key="priority"
        type="button"
        class="wb-row w-full"
        :aria-pressed="task?.priority === priority"
        :disabled="busy"
        @click="pickPriority(priority)"
      >
        <span class="flex-1 text-left">{{ PRIORITY_META[priority].label }}</span>
        <span class="text-xs" :style="{ color: PRIORITY_META[priority].colorVar }">
          {{ PRIORITY_META[priority].shortLabel }}
        </span>
      </button>
    </div>

    <form v-else-if="action === 'organize'" class="grid gap-3" @submit.prevent="submitMoveNode">
      <select v-model="targetNodeId" class="wb-field w-full" aria-label="目标知识板块" required>
        <option value="">选择目标板块</option>
        <option v-for="row in nodes" :key="row.id" :value="row.id">{{ row.pathLabel }}</option>
      </select>
      <p class="text-xs text-[var(--text-muted)]">移动主任务时，其下属单层子任务会自动级联迁移至目标板块。</p>
      <div class="flex justify-end gap-2">
        <button type="button" class="wb-button" :disabled="busy" @click="emit('close')">取消</button>
        <button type="submit" class="wb-button wb-primary" :disabled="busy || !targetNodeId">确认移动</button>
      </div>
    </form>

    <div v-else-if="action === 'snooze'" class="grid gap-1">
      <button
        v-for="preset in presets"
        :key="preset.label"
        type="button"
        class="wb-row w-full"
        :disabled="busy"
        @click="submitSnooze(preset.time)"
      >
        <span class="flex-1 text-left">{{ preset.label }}</span>
        <time class="tabular-nums text-xs text-[var(--text-muted)]" :datetime="preset.time">
          {{ timeFormat.format(new Date(preset.time)) }}
        </time>
      </button>
      <button
        type="button"
        class="wb-row w-full"
        :disabled="busy"
        :aria-expanded="customOpen"
        @click="customOpen = !customOpen"
      >
        自定义时间
      </button>
      <form v-if="customOpen" class="mt-1 flex flex-wrap gap-2" @submit.prevent="submitCustomSnooze">
        <input v-model="customTime" type="datetime-local" class="wb-field tabular-nums flex-1" required aria-label="唤醒时间" />
        <button type="submit" class="wb-button wb-primary" :disabled="busy">确认</button>
      </form>
      <button
        v-if="task?.snoozedUntil"
        type="button"
        class="wb-row w-full"
        :disabled="busy"
        @click="submitSnooze(null)"
      >
        取消暂缓
      </button>
    </div>

    <p v-if="error" class="wb-error mt-2 text-xs" role="alert">{{ error }}</p>
  </BaseModal>
</template>
