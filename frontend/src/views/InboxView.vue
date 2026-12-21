<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { computed, nextTick, ref, watch } from 'vue'
import { BookOpen, ChevronRight, Clock, Inbox, Plus, X } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCaptureInboxMutation, useInboxQuery, useKnowledgeTreeQuery, useOrganizeTaskMutation,
  useSnoozeInboxMutation, useUpdateTaskMutation,
} from '@/api/queries'
import { isSnoozed } from '@/api/snoozeCache'
import type { TaskPriority, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useInboxHotkeys, type InboxShortcut } from '@/composables/useHotkeys'
import { localFutureTime, snoozePresets } from '@/modules/inbox/snoozeTime'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole()
const workspaceId = computed(() => store.activeWorkspaceId)
const snoozed = ref(false)
const clock = ref(Date.now())
const activeInbox = useInboxQuery(workspaceId)
const allInbox = useInboxQuery(workspaceId, { includeSnoozed: true })
const tree = useKnowledgeTreeQuery(workspaceId)
const query = computed(() => snoozed.value ? allInbox : activeInbox)
const rows = computed(() => (query.value.data.value ?? [])
  .filter((task) => isSnoozed(task, clock.value) === snoozed.value)
  .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt)))
const nodeOptions = computed(() => flattenKnowledgeTree(tree.data.value ?? []))

watch(() => allInbox.data.value, (tasks, _, onCleanup) => {
  clock.value = Date.now()
  if (!tasks) return
  let timer: number | undefined
  function schedule() {
    const deadline = (tasks ?? []).reduce((earliest, task) => {
      const time = Date.parse(task.snoozedUntil ?? '')
      return time > clock.value ? Math.min(earliest, time) : earliest
    }, Infinity)
    if (!Number.isFinite(deadline)) return
    timer = window.setTimeout(() => {
      clock.value = Date.now()
      if (clock.value >= deadline) void activeInbox.refetch()
      schedule()
    }, Math.min(deadline - clock.value, 2_147_483_647))
  }
  schedule()
  onCleanup(() => window.clearTimeout(timer))
}, { immediate: true })

const capture = useCaptureInboxMutation()
const organize = useOrganizeTaskMutation()
const snooze = useSnoozeInboxMutation()
const update = useUpdateTaskMutation()
const busy = computed(() => organize.isPending.value || snooze.isPending.value || update.isPending.value)
const draft = ref('')
const selectedId = ref<UUID | null>(null)
const selected = computed(() => rows.value.find((task) => task.id === selectedId.value))
const actionTask = computed(() => rows.value.find((task) => task.id === dialogTaskId.value)
  ?? allInbox.data.value?.find((task) => task.id === dialogTaskId.value))
const nodeId = ref('')
const nodeField = ref<{ focus: () => void } | null>(null)
const action = ref<'snooze' | 'priority' | null>(null)
const dialogTaskId = ref<UUID | null>(null)
const customTime = ref('')
const customOpen = ref(false)
const presets = ref(snoozePresets())
const error = ref('')
const priorities: { value: TaskPriority; label: string }[] = [
  { value: 'urgent', label: '紧急' }, { value: 'high', label: '高优先级' },
  { value: 'medium', label: '中优先级' }, { value: 'low', label: '低优先级' },
  { value: 'none', label: '无优先级' },
]

watch(selectedId, () => { nodeId.value = '' })
watch(snoozed, () => { selectedId.value = null })

function openAction(next: InboxShortcut, id: UUID | null = selectedId.value) {
  if (next === 'status') return false
  if (busy.value || !id || !rows.value.some((task) => task.id === id)) return false
  selectedId.value = id
  if (next === 'organize') {
    void nextTick(() => nodeField.value?.focus())
    return true
  }
  dialogTaskId.value = id
  error.value = ''
  presets.value = snoozePresets()
  customTime.value = ''
  customOpen.value = false
  action.value = next
  return true
}

useInboxHotkeys(openAction)

async function submitCapture() {
  if (!workspaceId.value || !draft.value.trim() || capture.isPending.value) return
  try {
    await capture.mutateAsync({ workspaceId: workspaceId.value, payload: { title: draft.value.trim() } })
    draft.value = ''
    snoozed.value = false
    store.pushToast('已存入收件箱', 'success')
  } catch (problem) {
    store.pushToast(normalizeApiError(problem).message, 'error')
  }
}

async function submitOrganize() {
  if (!selected.value || busy.value || !nodeOptions.value.some((row) => row.id === nodeId.value)) return
  const task = selected.value
  try {
    await organize.mutateAsync({
      workspaceId: task.workspaceId, taskId: task.id, payload: { nodeId: nodeId.value, version: task.version },
    })
    selectedId.value = null
    store.pushToast('已归入板块，保留待整理状态', 'success')
  } catch (problem) {
    store.pushToast(normalizeApiError(problem).message, 'error')
  }
}

async function submitSnooze(until: string | null) {
  const task = actionTask.value
  if (!task || busy.value) return
  error.value = ''
  try {
    await snooze.mutateAsync({ task, until })
    action.value = null
    selectedId.value = null
    store.pushToast(until ? '已暂缓任务' : '已移回待整理', 'success')
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}

function submitCustom() {
  const time = localFutureTime(customTime.value)
  if (!time) {
    error.value = '请选择未来的时间。'
    return
  }
  void submitSnooze(time)
}

async function submitPriority(priority: TaskPriority) {
  const task = actionTask.value
  if (!task || busy.value) return
  error.value = ''
  try {
    await update.mutateAsync({
      workspaceId: task.workspaceId, taskId: task.id, payload: { priority, version: task.version },
    })
    action.value = null
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}

const dateFormat = new Intl.DateTimeFormat('zh-CN', { month: 'short', day: 'numeric' })
const timeFormat = new Intl.DateTimeFormat('zh-CN', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })

function displayDate(value: string) {
  const timestamp = new Date(value)
  const today = new Date()
  if (Date.now() - timestamp.getTime() < 60_000) return '刚刚'
  if (today.toDateString() === timestamp.toDateString()) return '今天'
  today.setDate(today.getDate() - 1)
  return today.toDateString() === timestamp.toDateString() ? '昨天' : dateFormat.format(timestamp)
}
</script>

<template>
  <section class="inbox-page">
    <header class="inbox-heading">
      <h1>收件箱</h1>
      <span class="wb-badge tabular-nums">{{ activeInbox.data.value?.length ?? 0 }} 项待整理</span>
    </header>
    <div class="inbox-body">
      <div class="inbox-list">
        <form v-if="!readOnly" class="inbox-capture" @submit.prevent="submitCapture">
          <Plus class="size-4 shrink-0 text-[var(--text-secondary)]" />
          <input v-model="draft" class="min-w-0 flex-1" required maxlength="300" aria-label="快速捕获标题" placeholder="记录一个学习想法或待整理任务…" />
          <button type="submit" class="wb-button" :disabled="!draft.trim() || capture.isPending.value">Enter 捕获</button>
        </form>

        <div class="mb-4 flex items-center justify-between gap-3">
          <h2 class="text-base font-semibold">{{ snoozed ? '已暂缓' : '待整理' }}</h2>
          <div role="group" aria-label="收件箱筛选" class="flex gap-1">
            <button type="button" :aria-pressed="!snoozed" class="wb-button" :disabled="busy" @click="snoozed = false">待整理</button>
            <button type="button" :aria-pressed="snoozed" class="wb-button" :disabled="busy" @click="snoozed = true">已暂缓</button>
          </div>
        </div>

        <p v-if="query.isLoading.value" role="status" class="wb-nav-hint">正在加载收件箱…</p>
        <div v-else-if="query.isError.value" role="alert" class="flex items-center gap-2">
          <span>{{ normalizeApiError(query.error.value).message }}</span>
          <button type="button" class="wb-button" @click="query.refetch()">重试</button>
        </div>
        <p v-else-if="!rows.length" class="wb-nav-hint">{{ snoozed ? '暂无暂缓事项' : '当前没有待整理的事项' }}</p>

        <ul class="grid gap-1" aria-label="收件箱事项">
          <li v-for="task in rows" :key="task.id" class="inbox-row" :class="{ 'is-current': selectedId === task.id }">
            <button type="button" class="inbox-select" :aria-pressed="selectedId === task.id" @click="selectedId = task.id">
              <Inbox class="size-4 shrink-0 text-[var(--text-secondary)]" />
              <span class="min-w-0 flex-1 truncate text-left">{{ task.title }}</span>
              <time class="shrink-0 text-xs tabular-nums text-[var(--text-muted)]" :datetime="snoozed && task.snoozedUntil ? task.snoozedUntil : task.createdAt">
                {{ snoozed && task.snoozedUntil ? timeFormat.format(new Date(task.snoozedUntil)) : displayDate(task.createdAt) }}
              </time>
            </button>
            <button type="button" v-if="!readOnly" class="wb-button shrink-0" :aria-label="`暂缓${task.title}`" :disabled="busy" @click="openAction('snooze', task.id)">
              <Clock class="size-4" /> 暂缓 <kbd>H</kbd>
            </button>
            <ChevronRight class="mr-3 size-4 shrink-0 text-[var(--text-muted)]" aria-hidden="true" />
          </li>
        </ul>
      </div>

      <aside v-if="selected" :key="selected.id" class="inbox-detail wb-drawer" aria-label="收件箱事项详情">
        <div class="flex items-center justify-between text-xs text-[var(--text-muted)]">
          <span>收件箱 / <span class="font-mono">{{ selected.identifier }}</span></span>
          <button type="button" class="wb-icon" aria-label="关闭事项详情" @click="selectedId = null"><X class="size-4" /></button>
        </div>
        <h2 class="my-3 max-w-[280px] break-words text-[22px] leading-8 font-semibold">{{ selected.title }}</h2>
        <div class="flex flex-wrap items-center gap-2">
          <span class="wb-badge">待整理</span>
          <button type="button" class="wb-button" :disabled="busy || readOnly" @click="openAction('priority')">
            {{ priorities.find((priority) => priority.value === selected?.priority)?.label }} <kbd>P</kbd>
          </button>
        </div>

        <form v-if="!readOnly" class="inbox-detail-section grid gap-3" @submit.prevent="submitOrganize">
          <h3 class="font-semibold">归入知识板块</h3>
          <div class="flex items-center gap-2">
            <BookOpen class="size-4 shrink-0 text-[var(--text-muted)]" />
            <ChoiceMenu v-model="nodeId" label="选择知识板块" :options="nodeOptions.map((row) => ({value:row.id,label:row.pathLabel}))" ref="nodeField" class="min-w-0 flex-1" />
          </div>
          <button type="submit" class="wb-button wb-primary justify-self-start" :disabled="busy || !nodeId">
            <Plus class="size-4" /> 归入板块 <kbd>M</kbd>
          </button>
          <p class="text-xs text-[var(--text-muted)]">归入后保留「待整理」状态。</p>
        </form>

        <div v-if="selected.description" class="inbox-detail-section">
          <h3 class="font-semibold">记录内容</h3>
          <p class="mt-3 break-words whitespace-pre-wrap text-[var(--text-secondary)]">{{ selected.description }}</p>
        </div>
      </aside>
    </div>

    <BaseModal :open="!!action" :busy="busy" :title="action === 'snooze' ? '暂缓' : '设置优先级'" @close="action = null">
      <div v-if="action === 'priority'" class="grid gap-1">
        <button v-for="priority in priorities" :key="priority.value" type="button" class="wb-row" :aria-pressed="actionTask?.priority === priority.value" :disabled="busy || !actionTask" @click="submitPriority(priority.value)">{{ priority.label }}</button>
      </div>
      <div v-else class="grid gap-1">
        <button v-for="preset in presets" :key="preset.label" type="button" class="wb-row" :disabled="busy || !actionTask" @click="submitSnooze(preset.time)">
          <span class="flex-1 text-left">{{ preset.label }}</span><time class="tabular-nums text-xs" :datetime="preset.time">{{ timeFormat.format(new Date(preset.time)) }}</time>
        </button>
        <button type="button" class="wb-row" :disabled="busy || !actionTask" :aria-expanded="customOpen" @click="customOpen = !customOpen">自定义时间</button>
        <form v-if="customOpen" class="flex flex-wrap gap-2" @submit.prevent="submitCustom">
          <input v-model="customTime" type="datetime-local" class="wb-field tabular-nums flex-1" required aria-label="唤醒时间" />
          <button type="submit" class="wb-button wb-primary" :disabled="busy || !actionTask">确认</button>
        </form>
        <button v-if="snoozed" type="button" class="wb-row" :disabled="busy || !actionTask" @click="submitSnooze(null)">取消暂缓</button>
      </div>
      <p v-if="error" class="wb-error mt-2" role="alert">{{ error }}</p>
    </BaseModal>
  </section>
</template>
