<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { computed, nextTick, ref } from 'vue'
import { BookOpenCheck, CalendarClock, ChevronDown, Plus, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import type { ReviewOutcome, ReviewRecordResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'
import { useCreateReviewMutation, useDeleteReviewMutation, useReviewsQuery } from './queries'
import { addDaysIsoDate, REVIEW_OUTCOME_META, todayIsoDate } from './timelineUtils'

const props = defineProps<{
  workspaceId: UUID
  nodeId?: UUID
  taskId?: UUID
  compact?: boolean
}>()

const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole(() => props.workspaceId)
const expanded = ref(!props.compact)
const composerOpen = ref(false)
const noteInput = ref<HTMLTextAreaElement | null>(null)
const outcome = ref<ReviewOutcome>('solid')
const note = ref('')
const nextReviewDate = ref('')
const quickPreset = ref<number | 'custom' | 'auto'>('auto')
const pendingDelete = ref<ReviewRecordResponse | null>(null)
const SMART_INTERVAL_DAYS = [1, 3, 7, 14, 30] as const

const queryParams = computed(() => ({
  nodeId: props.nodeId,
  taskId: props.taskId,
  limit: 30,
}))

const reviewsQuery = useReviewsQuery(
  computed(() => (props.workspaceId && (props.nodeId || props.taskId) ? props.workspaceId : null)),
  queryParams,
)
const createReview = useCreateReviewMutation()
const deleteReview = useDeleteReviewMutation()

const reviews = computed(() => reviewsQuery.data.value ?? [])
const priorSolidStreak = computed(() => {
  let streak = 0
  for (const item of reviews.value) {
    if (item.outcome === 'solid') streak += 1
    else break
  }
  return streak
})
const recommendedDays = computed(() => {
  if (outcome.value === 'revisit') return 1
  if (outcome.value === 'fuzzy') return 3
  if (priorSolidStreak.value <= 0) return 7
  if (priorSolidStreak.value === 1) return 14
  return 30
})
const recommendedIsoDate = computed(() => addDaysIsoDate(todayIsoDate(), recommendedDays.value))
const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function openComposer() {
  composerOpen.value = true
  void nextTick(() => noteInput.value?.focus())
}

function selectQuickDays(days: number | null) {
  if (days === null) {
    quickPreset.value = 'auto'
    nextReviewDate.value = ''
    return
  }
  quickPreset.value = days
  nextReviewDate.value = addDaysIsoDate(todayIsoDate(), days)
}

function handleCustomDateInput(value: string) {
  nextReviewDate.value = value
  quickPreset.value = value ? 'custom' : 'auto'
}

function onFormKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    void submitReview()
  }
}

async function submitReview() {
  if (!props.workspaceId || createReview.isPending.value) return
  if (!props.nodeId && !props.taskId) return
  try {
    const created = await createReview.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        nodeId: props.nodeId ?? null,
        taskId: props.taskId ?? null,
        outcome: outcome.value,
        note: note.value.trim() || null,
        nextReviewDate: nextReviewDate.value || null,
      },
    })
    note.value = ''
    nextReviewDate.value = ''
    quickPreset.value = 'auto'
    outcome.value = 'solid'
    composerOpen.value = false
    expanded.value = true
    const scheduleHint = created.nextReviewDate ? ` · 下次温习 ${created.nextReviewDate}` : ''
    store.pushToast(`已记录费曼复盘${scheduleHint}`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function confirmDelete() {
  const item = pendingDelete.value
  if (!item || deleteReview.isPending.value) return
  try {
    await deleteReview.mutateAsync({ workspaceId: props.workspaceId, reviewId: item.id })
    pendingDelete.value = null
    store.pushToast('已删除复习记录', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function outcomeBadgeClass(val: ReviewOutcome): string {
  if (val === 'solid') return 'bg-emerald-500/12 text-emerald-600 dark:text-emerald-400 border-emerald-500/25'
  if (val === 'fuzzy') return 'bg-amber-500/12 text-amber-600 dark:text-amber-400 border-amber-500/25'
  return 'bg-rose-500/12 text-rose-600 dark:text-rose-400 border-rose-500/25'
}
</script>

<template>
  <section class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]/60 p-3" aria-label="复习与费曼记录">
    <div class="flex items-center justify-between gap-2">
      <button
        type="button"
        class="flex items-center gap-1.5 text-left text-[13px] font-medium text-[var(--text-primary)] hover:text-[var(--accent)]"
        :aria-expanded="expanded"
        @click="expanded = !expanded"
      >
        <ChevronDown class="size-3.5 transition-transform" :class="{ '-rotate-90': !expanded }" />
        <BookOpenCheck class="size-3.5 text-[var(--text-muted)]" />
        <span>复习与费曼记录</span>
        <span class="rounded bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-muted)]">
          {{ reviews.length }}
        </span>
      </button>
      <button
        type="button"
        class="inline-flex items-center gap-1 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-2 py-1 text-[12px] text-[var(--text-primary)] hover:border-[var(--accent)]"
        v-if="!readOnly" @click="openComposer"
      >
        <Plus class="size-3.5" />
        记一次复习
      </button>
    </div>

    <div v-if="expanded" class="mt-2.5 space-y-2">
      <p v-if="reviewsQuery.isLoading.value" class="text-[12px] text-[var(--text-muted)]">正在加载复习记录…</p>
      <p v-else-if="!reviews.length" class="text-[12px] text-[var(--text-muted)]">
        暂无复习记录。
      </p>
      <ul v-else class="space-y-2">
        <li
          v-for="item in reviews"
          :key="item.id"
          class="group rounded-md border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)]/70 p-2.5"
        >
          <div class="flex items-center justify-between gap-2">
            <div class="flex flex-wrap items-center gap-2">
              <span
                class="rounded-full border px-2 py-0.5 text-[11px] font-medium"
                :class="outcomeBadgeClass(item.outcome)"
              >
                {{ REVIEW_OUTCOME_META[item.outcome].label }}
              </span>
              <span class="font-mono text-[11px] text-[var(--text-muted)]">
                {{ dateFormatter.format(new Date(item.reviewedAt)) }}
                <span v-if="item.reviewerDisplayName"> · {{ item.reviewerDisplayName }}</span>
              </span>
              <span
                v-if="item.nextReviewDate"
                class="inline-flex items-center gap-1 rounded bg-[var(--bg-surface)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
              >
                <CalendarClock class="size-3" /> 下次 {{ item.nextReviewDate }}
              </span>
            </div>
            <button
              type="button"
              v-if="!readOnly" aria-label="删除复习记录"
              class="rounded p-1 text-[var(--text-muted)] opacity-0 transition-opacity hover:text-rose-500 group-hover:opacity-100 focus:opacity-100"
              @click="pendingDelete = item"
            >
              <Trash2 class="size-3.5" />
            </button>
          </div>
          <p v-if="item.note" class="mt-1.5 whitespace-pre-wrap text-[12px] leading-relaxed text-[var(--text-primary)]">
            {{ item.note }}
          </p>
        </li>
      </ul>
    </div>

    <!-- Feynman Review Modal -->
    <BaseModal
      :open="composerOpen"
      :busy="createReview.isPending.value"
      size="lg"
      title="记录费曼复习与温习计划"
      subtitle="用自己的语言复述核心原理与易错边界，按需安排下次温习日期。"
      @close="composerOpen = false"
    >
      <form class="space-y-4" @submit.prevent="submitReview" @keydown="onFormKeydown">
        <div class="space-y-1.5">
          <span class="block text-xs font-medium text-[var(--text-secondary)]">当前复习体感</span>
          <div class="grid grid-cols-3 gap-2" role="radiogroup" aria-label="复习体感">
            <button
              v-for="opt in (['solid', 'fuzzy', 'revisit'] as const)"
              :key="opt"
              type="button"
              role="radio"
              :aria-checked="outcome === opt"
              class="rounded-lg border px-3 py-2 text-center text-xs font-medium transition-colors"
              :class="outcome === opt
                ? outcomeBadgeClass(opt)
                : 'border-[var(--border-subtle)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]'"
              @click="outcome = opt"
            >
              {{ REVIEW_OUTCOME_META[opt].label }}
            </button>
          </div>
        </div>

        <label class="block space-y-1.5">
          <span class="text-xs font-medium text-[var(--text-secondary)]">费曼复述与易错点（支持 Markdown）</span>
          <textarea
            ref="noteInput"
            v-model="note"
            rows="6"
            placeholder="尝试不看资料，用自己的话复述核心原理、推导过程、易错边界或待重学疑问…"
            class="wb-field w-full text-xs leading-relaxed"
          />
        </label>

        <div class="space-y-1.5">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <span class="inline-flex items-center gap-1 text-xs font-medium text-[var(--text-secondary)]">
              <CalendarClock class="size-3.5" /> 下次温习排期
            </span>
            <span class="font-mono text-[11px] text-[var(--text-muted)]">
              <template v-if="quickPreset === 'auto'">
                留空将自动按艾宾浩斯排至 {{ recommendedIsoDate }} (+{{ recommendedDays }}天)
              </template>
              <template v-else-if="nextReviewDate">
                已锁定：{{ nextReviewDate }}
              </template>
            </span>
          </div>
          <div class="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              class="rounded-full border px-2.5 py-1 text-xs transition-colors"
              :class="quickPreset === 'auto'
                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)] font-medium'
                : 'border-[var(--border-subtle)] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]'"
              @click="selectQuickDays(null)"
            >
              智能自动 (+{{ recommendedDays }}天)
            </button>
            <button
              v-for="days in SMART_INTERVAL_DAYS"
              :key="days"
              type="button"
              class="rounded-full border px-2.5 py-1 text-xs transition-colors"
              :class="quickPreset === days
                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)] font-medium'
                : days === recommendedDays && quickPreset === 'auto'
                  ? 'border-[var(--accent)]/40 text-[var(--text-primary)] hover:bg-[var(--bg-surface-hover)]'
                  : 'border-[var(--border-subtle)] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]'"
              @click="selectQuickDays(days)"
            >
              +{{ days }}天
            </button>
            <input
              :value="nextReviewDate"
              type="date"
              aria-label="自定义下次温习日期"
              class="wb-field h-7 px-2 py-0.5 text-xs"
              @input="handleCustomDateInput(($event.target as HTMLInputElement).value)"
            />
          </div>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-2 border-t border-[var(--border-subtle)] pt-3">
          <p class="text-[11px] text-[var(--text-muted)]">
            独立沉淀复习体感，不会重置已完成任务状态 · 支持 ⌘↵ / Ctrl+Enter 提交
          </p>
          <div class="flex items-center gap-2">
            <button
              type="button"
              class="wb-button"
              :disabled="createReview.isPending.value"
              @click="composerOpen = false"
            >
              取消
            </button>
            <button
              type="submit"
              :disabled="createReview.isPending.value"
              class="wb-button wb-primary"
            >
              {{ createReview.isPending.value ? '保存中…' : '保存复习' }}
            </button>
          </div>
        </div>
      </form>
    </BaseModal>

    <!-- Delete Review Confirmation Modal -->
    <BaseModal
      :open="Boolean(pendingDelete)"
      :busy="deleteReview.isPending.value"
      size="sm"
      title="删除复习记录"
      @close="pendingDelete = null"
    >
      <div class="space-y-4 text-xs">
        <p class="leading-relaxed text-[var(--text-secondary)]">
          确定删除这条费曼复习记录吗？
          <span class="mt-1 block text-[var(--text-muted)]">删除后该条记录无法恢复，但不会改变原任务的完成状态。</span>
        </p>
        <div class="flex justify-end gap-2">
          <button
            type="button"
            class="wb-button"
            :disabled="deleteReview.isPending.value"
            @click="pendingDelete = null"
          >
            取消
          </button>
          <button
            type="button"
            class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
            :disabled="deleteReview.isPending.value"
            @click="confirmDelete"
          >
            {{ deleteReview.isPending.value ? '删除中…' : '确认删除' }}
          </button>
        </div>
      </div>
    </BaseModal>
  </section>
</template>
