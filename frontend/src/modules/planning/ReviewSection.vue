<script setup lang="ts">
import { computed, ref } from 'vue'
import { BookOpenCheck, CalendarClock, ChevronDown, Plus, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import type { ReviewOutcome, UUID } from '@/api/types'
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
const expanded = ref(!props.compact)
const composerOpen = ref(false)
const outcome = ref<ReviewOutcome>('solid')
const note = ref('')
const nextReviewDate = ref('')
const quickPreset = ref<number | 'custom' | 'none'>('none')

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
const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function selectQuickDays(days: number | null) {
  if (days === null) {
    quickPreset.value = 'none'
    nextReviewDate.value = ''
    return
  }
  quickPreset.value = days
  nextReviewDate.value = addDaysIsoDate(todayIsoDate(), days)
}

function handleCustomDateInput(value: string) {
  nextReviewDate.value = value
  quickPreset.value = value ? 'custom' : 'none'
}

async function submitReview() {
  if (!props.workspaceId || createReview.isPending.value) return
  if (!props.nodeId && !props.taskId) return
  try {
    await createReview.mutateAsync({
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
    quickPreset.value = 'none'
    outcome.value = 'solid'
    composerOpen.value = false
    expanded.value = true
    store.pushToast('已记录一次复习与费曼复盘', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDelete(reviewId: UUID) {
  if (deleteReview.isPending.value) return
  try {
    await deleteReview.mutateAsync({ workspaceId: props.workspaceId, reviewId })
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
  <section class="rounded-lg border border-[var(--border)] bg-[var(--surface)]/60 p-3" aria-label="复习与费曼记录">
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
        <span class="rounded bg-[var(--surface-elevated)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-muted)]">
          {{ reviews.length }}
        </span>
      </button>
      <button
        type="button"
        class="inline-flex items-center gap-1 rounded-md border border-[var(--border)] bg-[var(--surface-elevated)] px-2 py-1 text-[12px] text-[var(--text-primary)] hover:border-[var(--accent)]"
        @click="expanded = true; composerOpen = !composerOpen"
      >
        <Plus class="size-3.5" />
        记一次复习
      </button>
    </div>

    <div v-if="expanded" class="mt-2.5 space-y-2.5">
      <form
        v-if="composerOpen"
        class="space-y-2.5 rounded-md border border-[var(--border)] bg-[var(--surface-elevated)] p-2.5"
        @submit.prevent="submitReview"
      >
        <div class="flex flex-wrap items-center gap-1.5">
          <span class="text-[11px] text-[var(--text-muted)]">复习体感</span>
          <button
            v-for="opt in (['solid', 'fuzzy', 'revisit'] as const)"
            :key="opt"
            type="button"
            class="rounded-full border px-2.5 py-0.5 text-[11px] font-medium transition-colors"
            :class="outcome === opt ? outcomeBadgeClass(opt) : 'border-[var(--border)] text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
            @click="outcome = opt"
          >
            {{ REVIEW_OUTCOME_META[opt].label }}
          </button>
        </div>

        <textarea
          v-model="note"
          rows="3"
          placeholder="用自己的话复述核心原理、易错边界或待重学疑问（支持 Markdown）…"
          class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[12px] text-[var(--text-primary)] outline-none focus:border-[var(--accent)]"
        />

        <div class="flex flex-wrap items-center gap-1.5">
          <span class="inline-flex items-center gap-1 text-[11px] text-[var(--text-muted)]">
            <CalendarClock class="size-3" /> 下次温习
          </span>
          <button
            type="button"
            class="rounded border px-2 py-0.5 text-[11px]"
            :class="quickPreset === 'none' ? 'border-[var(--accent)] text-[var(--accent)]' : 'border-[var(--border)] text-[var(--text-secondary)]'"
            @click="selectQuickDays(null)"
          >
            不设
          </button>
          <button
            v-for="days in [3, 7, 14, 30]"
            :key="days"
            type="button"
            class="rounded border px-2 py-0.5 text-[11px]"
            :class="quickPreset === days ? 'border-[var(--accent)] text-[var(--accent)]' : 'border-[var(--border)] text-[var(--text-secondary)]'"
            @click="selectQuickDays(days)"
          >
            +{{ days }}天
          </button>
          <input
            :value="nextReviewDate"
            type="date"
            aria-label="自定义下次温习日期"
            class="rounded border border-[var(--border)] bg-[var(--surface)] px-1.5 py-0.5 text-[11px] text-[var(--text-primary)]"
            @input="handleCustomDateInput(($event.target as HTMLInputElement).value)"
          />
        </div>

        <div class="flex items-center justify-between gap-2 pt-0.5">
          <p class="text-[11px] text-[var(--text-muted)]">
            独立记录复习体感，不会重置已完成任务状态。
          </p>
          <div class="flex items-center gap-1.5">
            <button
              type="button"
              class="rounded-md px-2.5 py-1 text-[12px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
              @click="composerOpen = false"
            >
              取消
            </button>
            <button
              type="submit"
              :disabled="createReview.isPending.value"
              class="rounded-md bg-[var(--accent)] px-3 py-1 text-[12px] font-medium text-white disabled:opacity-50"
            >
              {{ createReview.isPending.value ? '保存中…' : '保存复习' }}
            </button>
          </div>
        </div>
      </form>

      <p v-if="reviewsQuery.isLoading.value" class="text-[12px] text-[var(--text-muted)]">正在加载复习记录…</p>
      <p v-else-if="!reviews.length && !composerOpen" class="text-[12px] text-[var(--text-muted)]">
        暂无复习记录。可点击「记一次复习」沉淀费曼复述要点。
      </p>
      <ul v-else class="space-y-2">
        <li
          v-for="item in reviews"
          :key="item.id"
          class="group rounded-md border border-[var(--border)] bg-[var(--surface-elevated)]/70 p-2.5"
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
              </span>
              <span
                v-if="item.nextReviewDate"
                class="inline-flex items-center gap-1 rounded bg-[var(--surface)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
              >
                <CalendarClock class="size-3" /> 下次 {{ item.nextReviewDate }}
              </span>
            </div>
            <button
              type="button"
              aria-label="删除复习记录"
              class="rounded p-1 text-[var(--text-muted)] opacity-0 transition-opacity hover:text-rose-500 group-hover:opacity-100 focus:opacity-100"
              @click="handleDelete(item.id)"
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
  </section>
</template>
