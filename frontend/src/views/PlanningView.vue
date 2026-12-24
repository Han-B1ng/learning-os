<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { computed, nextTick, reactive, ref } from 'vue'
import {
  ArrowRightLeft,
  BookOpenCheck,
  CalendarRange,
  Check,
  CheckCircle2,
  Circle,
  Flag,
  GanttChart,
  Plus,
  Search,
  Trash2,
  Unlink,
} from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useAllWorkflowStatusesQuery, useKnowledgeTreeQuery, useTasksQuery } from '@/api/queries'
import type {
  CycleStatus,
  LearningCycleResponse,
  LearningMilestoneResponse,
  ReviewOutcome,
  ReviewRecordResponse,
  UUID,
} from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import {
  useAttachCycleTasksMutation,
  useAttachMilestoneTasksMutation,
  useCreateCycleMutation,
  useCreateMilestoneMutation,
  useCyclesQuery,
  useDeleteCycleMutation,
  useDeleteMilestoneMutation,
  useDeleteReviewMutation,
  useDetachCycleTaskMutation,
  useDetachMilestoneTaskMutation,
  useMilestonesQuery,
  useReviewSummaryQuery,
  useReviewsQuery,
  useRolloverCycleMutation,
  useUpdateCycleMutation,
  useUpdateMilestoneMutation,
} from '@/modules/planning/queries'
import {
  addDaysIsoDate,
  computeSpanPercent,
  computeTimelineWindow,
  CYCLE_STATUS_META,
  REVIEW_OUTCOME_META,
  todayIsoDate,
} from '@/modules/planning/timelineUtils'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

type PlanningTab = 'cycles' | 'milestones' | 'timeline' | 'reviews'

type AttachModalTarget =
  | { kind: 'cycle'; id: UUID; name: string; attachedIds: Set<UUID> }
  | { kind: 'milestone'; id: UUID; name: string; attachedIds: Set<UUID> }

type DeleteConfirmTarget =
  | { kind: 'cycle'; item: LearningCycleResponse }
  | { kind: 'milestone'; item: LearningMilestoneResponse }
  | { kind: 'review'; item: ReviewRecordResponse }

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole()
const drawerTaskId = useTaskPanel()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const activeTab = computed<PlanningTab>({
  get: () => {
    const tab = route.query.tab
    return tab === 'milestones' || tab === 'timeline' || tab === 'reviews' ? tab : 'cycles'
  },
  set: (tab) => {
    const query = { ...route.query, tab: tab === 'cycles' ? undefined : tab }
    void router.replace({ query })
  },
})
const reviewDueOnly = ref(true)
const today = todayIsoDate()

const cyclesQuery = useCyclesQuery(workspaceId)
const milestonesQuery = useMilestonesQuery(workspaceId)
const reviewSummaryQuery = useReviewSummaryQuery(workspaceId)
const reviewSummary = computed(() => reviewSummaryQuery.data.value ?? null)
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const statusesQuery = useAllWorkflowStatusesQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const nodeNameMap = computed(() => new Map(flatNodes.value.map((n) => [n.id, n.name])))
const reviewsQuery = useReviewsQuery(
  workspaceId,
  computed(() => ({
    dueBefore: reviewDueOnly.value ? today : undefined,
    limit: 50,
  })),
)

const createCycleMut = useCreateCycleMutation()
const updateCycleMut = useUpdateCycleMutation()
const deleteCycleMut = useDeleteCycleMutation()
const attachCycleTasksMut = useAttachCycleTasksMutation()
const detachCycleTaskMut = useDetachCycleTaskMutation()
const rolloverCycleMut = useRolloverCycleMutation()

const createMilestoneMut = useCreateMilestoneMutation()
const updateMilestoneMut = useUpdateMilestoneMutation()
const deleteMilestoneMut = useDeleteMilestoneMutation()
const attachMilestoneTasksMut = useAttachMilestoneTasksMutation()
const detachMilestoneTaskMut = useDetachMilestoneTaskMutation()
const deleteReviewMut = useDeleteReviewMutation()

const cycles = computed(() => cyclesQuery.data.value ?? [])
const milestones = computed(() => milestonesQuery.data.value ?? [])
const reviews = computed(() => reviewsQuery.data.value ?? [])
const workspaceTasks = computed(() =>
  (tasksQuery.data.value ?? []).filter((t) => !t.parentTaskId && !t.archivedAt),
)
const datedTasks = computed(() =>
  workspaceTasks.value.filter((t) => Boolean(t.startDate || t.dueDate)),
)

const timelineWindow = computed(() =>
  computeTimelineWindow(cycles.value, milestones.value, datedTasks.value, today),
)

// ---- Cycle modal form state ----
const cycleFormOpen = ref(false)
const cycleNameInput = ref<HTMLInputElement | null>(null)
const editingCycleId = ref<UUID | null>(null)
const editingCycleVersion = ref<number | undefined>(undefined)
const cycleForm = reactive({
  name: '',
  goal: '',
  startDate: today,
  endDate: addDaysIsoDate(today, 13),
  status: 'active' as CycleStatus,
})
const cycleFormBusy = computed(() => createCycleMut.isPending.value || updateCycleMut.isPending.value)

function openCreateCycle() {
  editingCycleId.value = null
  editingCycleVersion.value = undefined
  cycleForm.name = ''
  cycleForm.goal = ''
  cycleForm.startDate = today
  cycleForm.endDate = addDaysIsoDate(today, 13)
  cycleForm.status = 'active'
  cycleFormOpen.value = true
  void nextTick(() => cycleNameInput.value?.focus())
}

function openEditCycle(cycle: LearningCycleResponse) {
  editingCycleId.value = cycle.id
  editingCycleVersion.value = cycle.version
  cycleForm.name = cycle.name
  cycleForm.goal = cycle.goal ?? ''
  cycleForm.startDate = cycle.startDate
  cycleForm.endDate = cycle.endDate
  cycleForm.status = cycle.status
  cycleFormOpen.value = true
  void nextTick(() => cycleNameInput.value?.focus())
}

async function submitCycleForm() {
  if (!workspaceId.value || !cycleForm.name.trim() || cycleFormBusy.value) return
  if (cycleForm.startDate > cycleForm.endDate) {
    store.pushToast('开始日期不能晚于结束日期', 'error')
    return
  }
  try {
    if (editingCycleId.value) {
      await updateCycleMut.mutateAsync({
        workspaceId: workspaceId.value,
        cycleId: editingCycleId.value,
        payload: {
          version: editingCycleVersion.value,
          name: cycleForm.name.trim(),
          goal: cycleForm.goal.trim() || null,
          startDate: cycleForm.startDate,
          endDate: cycleForm.endDate,
          status: cycleForm.status,
        },
      })
      store.pushToast('已更新学习周期', 'success')
    } else {
      await createCycleMut.mutateAsync({
        workspaceId: workspaceId.value,
        payload: {
          name: cycleForm.name.trim(),
          goal: cycleForm.goal.trim() || null,
          startDate: cycleForm.startDate,
          endDate: cycleForm.endDate,
          status: cycleForm.status,
        },
      })
      store.pushToast('已创建学习周期', 'success')
    }
    cycleFormOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function onCycleFormKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    void submitCycleForm()
  }
}

// ---- Batch task attach modal (shared by Cycle & Milestone) ----
const attachTarget = ref<AttachModalTarget | null>(null)
const attachSearchInput = ref<HTMLInputElement | null>(null)
const attachQuery = ref('')
const selectedAttachIds = ref<Set<UUID>>(new Set())
const attachBusy = computed(
  () => attachCycleTasksMut.isPending.value || attachMilestoneTasksMut.isPending.value,
)

function openAttachModal(kind: 'cycle' | 'milestone', item: LearningCycleResponse | LearningMilestoneResponse) {
  attachTarget.value = {
    kind,
    id: item.id,
    name: item.name,
    attachedIds: new Set(item.tasks.map((t) => t.id)),
  }
  attachQuery.value = ''
  selectedAttachIds.value = new Set()
  void nextTick(() => attachSearchInput.value?.focus())
}

const attachCandidates = computed(() => {
  const target = attachTarget.value
  if (!target) return []
  const q = attachQuery.value.trim().toLowerCase()
  return workspaceTasks.value.filter((t) => {
    if (target.attachedIds.has(t.id)) return false
    if (!q) return true
    const nodeName = (t.nodeId ? nodeNameMap.value.get(t.nodeId) : '') ?? ''
    return (
      t.identifier.toLowerCase().includes(q) ||
      t.title.toLowerCase().includes(q) ||
      nodeName.toLowerCase().includes(q)
    )
  })
})

const allFilteredSelected = computed(() => {
  const candidates = attachCandidates.value
  if (!candidates.length) return false
  return candidates.every((t) => selectedAttachIds.value.has(t.id))
})

function toggleAttachSelection(taskId: UUID) {
  const next = new Set(selectedAttachIds.value)
  if (next.has(taskId)) next.delete(taskId)
  else next.add(taskId)
  selectedAttachIds.value = next
}

function toggleSelectAllFiltered() {
  const candidates = attachCandidates.value
  const next = new Set(selectedAttachIds.value)
  if (allFilteredSelected.value) {
    for (const t of candidates) next.delete(t.id)
  } else {
    for (const t of candidates) next.add(t.id)
  }
  selectedAttachIds.value = next
}

async function submitAttachTasks() {
  const target = attachTarget.value
  const ids = Array.from(selectedAttachIds.value)
  if (!workspaceId.value || !target || !ids.length || attachBusy.value) return
  try {
    if (target.kind === 'cycle') {
      await attachCycleTasksMut.mutateAsync({
        workspaceId: workspaceId.value,
        cycleId: target.id,
        payload: { taskIds: ids },
      })
      store.pushToast(`已挂载 ${ids.length} 项任务到周期`, 'success')
    } else {
      await attachMilestoneTasksMut.mutateAsync({
        workspaceId: workspaceId.value,
        milestoneId: target.id,
        payload: { taskIds: ids },
      })
      store.pushToast(`已挂载 ${ids.length} 项任务到里程碑`, 'success')
    }
    attachTarget.value = null
    selectedAttachIds.value = new Set()
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function onAttachKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter' && selectedAttachIds.value.size > 0) {
    event.preventDefault()
    void submitAttachTasks()
  }
}

async function handleDetachCycleTask(cycleId: UUID, taskId: UUID) {
  if (!workspaceId.value) return
  try {
    await detachCycleTaskMut.mutateAsync({ workspaceId: workspaceId.value, cycleId, taskId })
    store.pushToast('已从周期移除任务（不影响原任务）', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// ---- Rollover modal ----
const rolloverSource = ref<LearningCycleResponse | null>(null)
const rolloverTargetId = ref<UUID>('')
const rolloverMarkCompleted = ref(true)

const rolloverTargetCycles = computed(() => {
  if (!rolloverSource.value) return []
  return cycles.value.filter((c) => c.id !== rolloverSource.value!.id)
})

const rolloverIncompleteCount = computed(() => {
  const src = rolloverSource.value
  if (!src) return 0
  return Math.max(0, src.totalTaskCount - src.doneTaskCount)
})

function openRolloverModal(cycle: LearningCycleResponse) {
  rolloverSource.value = cycle
  const candidates = cycles.value.filter((c) => c.id !== cycle.id)
  rolloverTargetId.value = candidates[0]?.id ?? ''
  rolloverMarkCompleted.value = true
}

async function submitRolloverCycle() {
  const src = rolloverSource.value
  if (!workspaceId.value || !src || !rolloverTargetId.value || rolloverCycleMut.isPending.value) return
  try {
    const res = await rolloverCycleMut.mutateAsync({
      workspaceId: workspaceId.value,
      cycleId: src.id,
      payload: {
        targetCycleId: rolloverTargetId.value,
        markSourceCompleted: rolloverMarkCompleted.value,
      },
    })
    rolloverSource.value = null
    rolloverTargetId.value = ''
    store.pushToast(`已结转 ${res.rolledOverCount} 项未完成任务到目标周期`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// ---- Milestone modal form state ----
const milestoneFormOpen = ref(false)
const milestoneNameInput = ref<HTMLInputElement | null>(null)
const editingMilestoneId = ref<UUID | null>(null)
const editingMilestoneVersion = ref<number | undefined>(undefined)
const milestoneForm = reactive({
  name: '',
  description: '',
  targetDate: '',
  sort: 0,
})
const milestoneFormBusy = computed(
  () => createMilestoneMut.isPending.value || updateMilestoneMut.isPending.value,
)

function openCreateMilestone() {
  editingMilestoneId.value = null
  editingMilestoneVersion.value = undefined
  milestoneForm.name = ''
  milestoneForm.description = ''
  milestoneForm.targetDate = ''
  milestoneForm.sort = milestones.value.length * 10
  milestoneFormOpen.value = true
  void nextTick(() => milestoneNameInput.value?.focus())
}

function openEditMilestone(m: LearningMilestoneResponse) {
  editingMilestoneId.value = m.id
  editingMilestoneVersion.value = m.version
  milestoneForm.name = m.name
  milestoneForm.description = m.description ?? ''
  milestoneForm.targetDate = m.targetDate ?? ''
  milestoneForm.sort = m.sort
  milestoneFormOpen.value = true
  void nextTick(() => milestoneNameInput.value?.focus())
}

async function submitMilestoneForm() {
  if (!workspaceId.value || !milestoneForm.name.trim() || milestoneFormBusy.value) return
  try {
    if (editingMilestoneId.value) {
      await updateMilestoneMut.mutateAsync({
        workspaceId: workspaceId.value,
        milestoneId: editingMilestoneId.value,
        payload: {
          version: editingMilestoneVersion.value,
          name: milestoneForm.name.trim(),
          description: milestoneForm.description.trim() || null,
          targetDate: milestoneForm.targetDate || null,
          clearTargetDate: !milestoneForm.targetDate,
          sort: milestoneForm.sort,
        },
      })
      store.pushToast('已更新里程碑', 'success')
    } else {
      await createMilestoneMut.mutateAsync({
        workspaceId: workspaceId.value,
        payload: {
          name: milestoneForm.name.trim(),
          description: milestoneForm.description.trim() || null,
          targetDate: milestoneForm.targetDate || null,
          sort: milestoneForm.sort,
        },
      })
      store.pushToast('已创建里程碑', 'success')
    }
    milestoneFormOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function onMilestoneFormKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    void submitMilestoneForm()
  }
}

async function toggleMilestoneCompleted(m: LearningMilestoneResponse) {
  if (!workspaceId.value) return
  try {
    await updateMilestoneMut.mutateAsync({
      workspaceId: workspaceId.value,
      milestoneId: m.id,
      payload: {
        version: m.version,
        completed: !m.completed,
      },
    })
    store.pushToast(m.completed ? '已取消里程碑达成确认' : '已人工确认达成里程碑', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDetachMilestoneTask(milestoneId: UUID, taskId: UUID) {
  if (!workspaceId.value) return
  try {
    await detachMilestoneTaskMut.mutateAsync({
      workspaceId: workspaceId.value,
      milestoneId,
      taskId,
    })
    store.pushToast('已从里程碑移除任务', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// ---- Delete confirmation modal (Cycle / Milestone / Review) ----
const deleteConfirm = ref<DeleteConfirmTarget | null>(null)
const deleteBusy = computed(
  () =>
    deleteCycleMut.isPending.value ||
    deleteMilestoneMut.isPending.value ||
    deleteReviewMut.isPending.value,
)

const deleteModalTitle = computed(() => {
  if (!deleteConfirm.value) return ''
  if (deleteConfirm.value.kind === 'cycle') return '删除学习周期'
  if (deleteConfirm.value.kind === 'milestone') return '删除阶段里程碑'
  return '删除复习记录'
})

async function confirmDelete() {
  const target = deleteConfirm.value
  if (!workspaceId.value || !target || deleteBusy.value) return
  try {
    if (target.kind === 'cycle') {
      await deleteCycleMut.mutateAsync({ workspaceId: workspaceId.value, cycleId: target.item.id })
      store.pushToast(`已删除周期「${target.item.name}」`, 'success')
    } else if (target.kind === 'milestone') {
      await deleteMilestoneMut.mutateAsync({ workspaceId: workspaceId.value, milestoneId: target.item.id })
      store.pushToast(`已删除里程碑「${target.item.name}」`, 'success')
    } else {
      await deleteReviewMut.mutateAsync({ workspaceId: workspaceId.value, reviewId: target.item.id })
      store.pushToast('已删除复习记录', 'success')
    }
    deleteConfirm.value = null
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function masteryPct(count: number, total: number): number {
  return total > 0 ? Math.round((count / total) * 100) : 0
}

function progressPercent(done: number, total: number): number {
  return total > 0 ? Math.round((done / total) * 100) : 0
}

function cycleStatusClass(status: CycleStatus): string {
  if (status === 'active') return 'bg-sky-500/12 text-sky-600 dark:text-sky-400 border-sky-500/25'
  if (status === 'upcoming') return 'bg-violet-500/12 text-violet-600 dark:text-violet-400 border-violet-500/25'
  return 'bg-emerald-500/12 text-emerald-600 dark:text-emerald-400 border-emerald-500/25'
}

function reviewOutcomeClass(outcome: ReviewOutcome): string {
  if (outcome === 'solid') return 'bg-emerald-500/12 text-emerald-600 dark:text-emerald-400 border-emerald-500/25'
  if (outcome === 'fuzzy') return 'bg-amber-500/12 text-amber-600 dark:text-amber-400 border-amber-500/25'
  return 'bg-rose-500/12 text-rose-600 dark:text-rose-400 border-rose-500/25'
}
</script>

<template>
  <div class="node-workspace-main overflow-y-auto p-5">
    <div class="mx-auto max-w-5xl space-y-5">
      <header class="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 class="text-lg font-semibold text-[var(--text-primary)]">跨板块规划与复习</h1>
          <p class="mt-0.5 text-[12px] text-[var(--text-muted)]">
            以周期、里程碑和时间轴统筹推进跨板块任务（不改变任务所属板块），独立记录费曼复习与温习计划。
          </p>
        </div>
        <div class="flex items-center gap-2">
          <button
            v-if="!readOnly && activeTab === 'cycles'"
            type="button"
            class="wb-button wb-primary"
            @click="openCreateCycle"
          >
            <Plus class="size-3.5" /> 新建周期
          </button>
          <button
            v-else-if="!readOnly && activeTab === 'milestones'"
            type="button"
            class="wb-button wb-primary"
            @click="openCreateMilestone"
          >
            <Plus class="size-3.5" /> 新建里程碑
          </button>
        </div>
      </header>

      <!-- V3.7 Learning Review & Mastery Digest -->
      <section
        v-if="reviewSummary"
        class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-4"
        aria-label="学习复盘与掌握度概览"
      >
        <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--border-subtle)] pb-2.5">
          <div class="flex items-center gap-2">
            <BookOpenCheck class="size-4 text-[var(--accent)]" />
            <h2 class="text-[13px] font-semibold text-[var(--text-primary)]">学习复盘与掌握度概览</h2>
          </div>
          <div class="flex flex-wrap items-center gap-2 font-mono text-[11px] text-[var(--text-muted)]">
            <span>近 7 天复盘 <strong class="text-[var(--text-primary)]">{{ reviewSummary.reviewedLast7Days }}</strong> 次</span>
            <span>·</span>
            <span>近 30 天 <strong class="text-[var(--text-primary)]">{{ reviewSummary.reviewedLast30Days }}</strong> 次</span>
            <span
              v-if="reviewSummary.overdueCount + reviewSummary.dueTodayCount > 0"
              class="rounded-full border border-amber-500/30 bg-amber-500/10 px-2 py-0.5 text-amber-600 dark:text-amber-400"
            >
              待温习 {{ reviewSummary.overdueCount + reviewSummary.dueTodayCount }}（逾期 {{ reviewSummary.overdueCount }}）
            </span>
          </div>
        </div>

        <div class="mt-3 grid gap-4 md:grid-cols-2">
          <!-- Mastery Stacked Bar -->
          <div class="space-y-2">
            <div class="flex items-center justify-between text-[11px]">
              <span class="font-medium text-[var(--text-secondary)]">知识掌握度分布（按最新复盘去重）</span>
              <span class="font-mono text-[var(--text-muted)]">共 {{ reviewSummary.masteryBreakdown.totalCount }} 项</span>
            </div>
            <div class="flex h-2.5 overflow-hidden rounded-full bg-[var(--bg-surface-subtle)]">
              <div
                v-if="reviewSummary.masteryBreakdown.solidCount > 0"
                class="bg-emerald-500 transition-all"
                :style="{ width: masteryPct(reviewSummary.masteryBreakdown.solidCount, reviewSummary.masteryBreakdown.totalCount) + '%' }"
                :title="`稳固 Solid: ${reviewSummary.masteryBreakdown.solidCount}`"
              />
              <div
                v-if="reviewSummary.masteryBreakdown.fuzzyCount > 0"
                class="bg-amber-500 transition-all"
                :style="{ width: masteryPct(reviewSummary.masteryBreakdown.fuzzyCount, reviewSummary.masteryBreakdown.totalCount) + '%' }"
                :title="`模糊 Fuzzy: ${reviewSummary.masteryBreakdown.fuzzyCount}`"
              />
              <div
                v-if="reviewSummary.masteryBreakdown.revisitCount > 0"
                class="bg-rose-500 transition-all"
                :style="{ width: masteryPct(reviewSummary.masteryBreakdown.revisitCount, reviewSummary.masteryBreakdown.totalCount) + '%' }"
                :title="`需重学 Revisit: ${reviewSummary.masteryBreakdown.revisitCount}`"
              />
            </div>
            <div class="flex flex-wrap items-center gap-3 text-[11px] text-[var(--text-secondary)]">
              <span class="inline-flex items-center gap-1.5">
                <i class="inline-block size-2 rounded-full bg-emerald-500" />
                Solid <strong class="font-mono">{{ reviewSummary.masteryBreakdown.solidCount }}</strong>
                <span class="font-mono text-[var(--text-muted)]">({{ masteryPct(reviewSummary.masteryBreakdown.solidCount, reviewSummary.masteryBreakdown.totalCount) }}%)</span>
              </span>
              <span class="inline-flex items-center gap-1.5">
                <i class="inline-block size-2 rounded-full bg-amber-500" />
                Fuzzy <strong class="font-mono">{{ reviewSummary.masteryBreakdown.fuzzyCount }}</strong>
              </span>
              <span class="inline-flex items-center gap-1.5">
                <i class="inline-block size-2 rounded-full bg-rose-500" />
                Revisit <strong class="font-mono">{{ reviewSummary.masteryBreakdown.revisitCount }}</strong>
              </span>
            </div>
          </div>

          <!-- Cycle & Milestone Digest -->
          <div class="space-y-2 border-t border-[var(--border-subtle)] pt-3 md:border-l md:border-t-0 md:pl-4 md:pt-0">
            <div class="flex flex-wrap items-center justify-between gap-2 text-[11px]">
              <span class="font-medium text-[var(--text-secondary)]">周期与里程碑沉淀</span>
              <div class="flex items-center gap-2 font-mono text-[var(--text-muted)]">
                <span>周期 {{ reviewSummary.cycleDigest.completedCycles }}/{{ reviewSummary.cycleDigest.totalCycles }} 已完成</span>
                <span>·</span>
                <span>里程碑 {{ reviewSummary.cycleDigest.completedMilestones }}/{{ reviewSummary.cycleDigest.totalMilestones }} 已达成</span>
              </div>
            </div>
            <div v-if="reviewSummary.cycleDigest.recentCompletedCycles.length" class="flex flex-wrap gap-1.5">
              <span
                v-for="rc in reviewSummary.cycleDigest.recentCompletedCycles"
                :key="rc.id"
                class="inline-flex items-center gap-1 rounded border border-emerald-500/25 bg-emerald-500/8 px-2 py-0.5 text-[11px] text-emerald-700 dark:text-emerald-300"
              >
                <CheckCircle2 class="size-3 shrink-0" />
                <span>{{ rc.name }}</span>
                <span class="font-mono text-[10px] opacity-75">{{ rc.endDate }}</span>
              </span>
            </div>
            <p v-else class="text-[11px] text-[var(--text-muted)]">
              当前活跃周期 {{ reviewSummary.cycleDigest.activeCycles }} 个，尚无已结清的历史周期。
            </p>
          </div>
        </div>
      </section>

      <!-- Tabs -->
      <nav class="flex flex-wrap gap-1 border-b border-[var(--border-subtle)] pb-2" aria-label="规划视图切换">
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors max-md:min-h-11"
          :class="activeTab === 'cycles' ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'cycles'"
        >
          <CalendarRange class="size-4" />
          周期与冲刺
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ cycles.length }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors max-md:min-h-11"
          :class="activeTab === 'milestones' ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'milestones'"
        >
          <Flag class="size-4" />
          阶段里程碑
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ milestones.length }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors max-md:min-h-11"
          :class="activeTab === 'timeline' ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'timeline'"
        >
          <GanttChart class="size-4" />
          时间轴
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors max-md:min-h-11"
          :class="activeTab === 'reviews' ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'reviews'"
        >
          <BookOpenCheck class="size-4" />
          待温习回顾
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ reviews.length }}</span>
        </button>
      </nav>

      <!-- Tab 1: Cycles & Sprints -->
      <section v-if="activeTab === 'cycles'" class="space-y-4">
        <p v-if="cyclesQuery.isLoading.value" class="text-[13px] text-[var(--text-muted)]">正在加载周期…</p>
        <div v-else-if="!cycles.length" class="rounded-lg border border-dashed border-[var(--border-subtle)] p-6 text-center text-[13px] text-[var(--text-muted)]">
          暂无学习周期。点击右上角「新建周期」规划未来 1~2 周的跨板块推进重点。
        </div>

        <article
          v-for="cycle in cycles"
          :key="cycle.id"
          class="space-y-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-4"
        >
          <div class="flex flex-wrap items-start justify-between gap-2">
            <div class="space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <h3 class="text-sm font-semibold text-[var(--text-primary)]">{{ cycle.name }}</h3>
                <span
                  class="rounded-full border px-2 py-0.5 text-[11px] font-medium"
                  :class="cycleStatusClass(cycle.status)"
                >
                  {{ CYCLE_STATUS_META[cycle.status].label }}
                </span>
                <span class="font-mono text-[11px] text-[var(--text-muted)]">
                  {{ cycle.startDate }} → {{ cycle.endDate }}
                </span>
              </div>
              <p v-if="cycle.goal" class="text-[12px] text-[var(--text-secondary)]">{{ cycle.goal }}</p>
            </div>
            <div class="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                class="rounded border border-[var(--border-subtle)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
                :disabled="readOnly" @click="openAttachModal('cycle', cycle)"
              >
                + 挂载任务
              </button>
              <button
                v-if="!readOnly && cycles.length > 1"
                type="button"
                class="inline-flex items-center gap-1 rounded border border-[var(--border-subtle)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
                @click="openRolloverModal(cycle)"
              >
                <ArrowRightLeft class="size-3" /> Rollover 结转
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border-subtle)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
                :disabled="readOnly" @click="openEditCycle(cycle)"
              >
                编辑
              </button>
              <button
                type="button"
                v-if="!readOnly" aria-label="删除周期"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="deleteConfirm = { kind: 'cycle', item: cycle }"
              >
                <Trash2 class="size-3.5" />
              </button>
            </div>
          </div>

          <!-- Execution Progress Bar -->
          <div class="space-y-1">
            <div class="flex items-center justify-between text-[11px] text-[var(--text-muted)]">
              <span>周期任务执行进度（仅统计已挂载任务，非知识掌握度）</span>
              <span class="font-mono">
                {{ cycle.doneTaskCount }} / {{ cycle.totalTaskCount }} ({{ progressPercent(cycle.doneTaskCount, cycle.totalTaskCount) }}%)
              </span>
            </div>
            <div class="h-1.5 overflow-hidden rounded-full bg-[var(--bg-surface-subtle)]">
              <div
                class="h-full rounded-full bg-[var(--accent)] transition-all"
                :style="{ width: progressPercent(cycle.doneTaskCount, cycle.totalTaskCount) + '%' }"
              />
            </div>
          </div>

          <!-- Attached tasks -->
          <ul v-if="cycle.tasks.length" class="divide-y divide-[var(--border-subtle)] rounded-md border border-[var(--border-subtle)]">
            <li
              v-for="t in cycle.tasks"
              :key="t.id"
              class="flex items-center justify-between gap-2 px-3 py-2 text-[12px] hover:bg-[var(--bg-surface-hover)]/60"
            >
              <button
                type="button"
                class="flex min-w-0 flex-1 items-center gap-2 text-left"
                @click="drawerTaskId = t.id"
              >
                <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ t.issueKey }}</span>
                <span
                  class="truncate font-medium"
                  :class="t.statusCategory === 'done' ? 'line-through text-[var(--text-muted)]' : 'text-[var(--text-primary)]'"
                >
                  {{ t.title }}
                </span>
                <span v-if="t.nodeName" class="shrink-0 rounded bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-muted)]">
                  {{ t.nodeName }}
                </span>
                <span class="shrink-0 rounded border border-[var(--border-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-secondary)]">
                  {{ t.statusName }}
                </span>
              </button>
              <button
                type="button"
                aria-label="移出周期"
                v-if="!readOnly" title="移出周期（不删除原任务）"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="handleDetachCycleTask(cycle.id, t.id)"
              >
                <Unlink class="size-3.5" />
              </button>
            </li>
          </ul>
          <p v-else class="text-[12px] text-[var(--text-muted)]">暂未挂载任务。</p>
        </article>
      </section>

      <!-- Tab 2: Milestones -->
      <section v-else-if="activeTab === 'milestones'" class="space-y-4">
        <p v-if="milestonesQuery.isLoading.value" class="text-[13px] text-[var(--text-muted)]">正在加载里程碑…</p>
        <div v-else-if="!milestones.length" class="rounded-lg border border-dashed border-[var(--border-subtle)] p-6 text-center text-[13px] text-[var(--text-muted)]">
          暂无阶段里程碑。里程碑用于标记跨板块的关键学习节点，需由你人工确认达成。
        </div>

        <article
          v-for="m in milestones"
          :key="m.id"
          class="space-y-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-4"
        >
          <div class="flex flex-wrap items-start justify-between gap-3">
            <div class="space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <h3 class="text-sm font-semibold text-[var(--text-primary)]">{{ m.name }}</h3>
                <span
                  v-if="m.targetDate"
                  class="rounded bg-[var(--bg-surface-subtle)] px-2 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
                >
                  目标 {{ m.targetDate }}
                </span>
                <span
                  v-if="m.completed"
                  class="inline-flex items-center gap-1 rounded-full border border-emerald-500/25 bg-emerald-500/12 px-2 py-0.5 text-[11px] font-medium text-emerald-600 dark:text-emerald-400"
                >
                  <CheckCircle2 class="size-3" /> 已人工确认达成
                </span>
              </div>
              <p v-if="m.description" class="text-[12px] text-[var(--text-secondary)]">{{ m.description }}</p>
            </div>
            <div class="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                class="inline-flex items-center gap-1 rounded border px-2.5 py-1 text-[11px] font-medium"
                :class="m.completed
                  ? 'border-emerald-500/30 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400'
                  : 'border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] text-[var(--text-primary)] hover:border-[var(--accent)]'"
                :disabled="readOnly" @click="toggleMilestoneCompleted(m)"
              >
                <CheckCircle2 v-if="m.completed" class="size-3.5" />
                <Circle v-else class="size-3.5" />
                {{ m.completed ? '取消达成确认' : '确认达成里程碑' }}
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border-subtle)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
                :disabled="readOnly" @click="openAttachModal('milestone', m)"
              >
                + 挂载任务
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border-subtle)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
                :disabled="readOnly" @click="openEditMilestone(m)"
              >
                编辑
              </button>
              <button
                type="button"
                v-if="!readOnly" aria-label="删除里程碑"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="deleteConfirm = { kind: 'milestone', item: m }"
              >
                <Trash2 class="size-3.5" />
              </button>
            </div>
          </div>

          <div class="space-y-1">
            <div class="flex items-center justify-between text-[11px] text-[var(--text-muted)]">
              <span>关联任务进度（任务全部完成也不会自动结清里程碑，需人工确认）</span>
              <span class="font-mono">
                {{ m.doneTaskCount }} / {{ m.totalTaskCount }} ({{ progressPercent(m.doneTaskCount, m.totalTaskCount) }}%)
              </span>
            </div>
            <div class="h-1.5 overflow-hidden rounded-full bg-[var(--bg-surface-subtle)]">
              <div
                class="h-full rounded-full bg-emerald-500 transition-all"
                :style="{ width: progressPercent(m.doneTaskCount, m.totalTaskCount) + '%' }"
              />
            </div>
          </div>

          <ul v-if="m.tasks.length" class="divide-y divide-[var(--border-subtle)] rounded-md border border-[var(--border-subtle)]">
            <li
              v-for="t in m.tasks"
              :key="t.id"
              class="flex items-center justify-between gap-2 px-3 py-2 text-[12px] hover:bg-[var(--bg-surface-hover)]/60"
            >
              <button
                type="button"
                class="flex min-w-0 flex-1 items-center gap-2 text-left"
                @click="drawerTaskId = t.id"
              >
                <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ t.issueKey }}</span>
                <span
                  class="truncate font-medium"
                  :class="t.statusCategory === 'done' ? 'line-through text-[var(--text-muted)]' : 'text-[var(--text-primary)]'"
                >
                  {{ t.title }}
                </span>
                <span class="shrink-0 rounded border border-[var(--border-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-secondary)]">
                  {{ t.statusName }}
                </span>
              </button>
              <button
                type="button"
                aria-label="移出里程碑"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="handleDetachMilestoneTask(m.id, t.id)"
              >
                <Unlink class="size-3.5" />
              </button>
            </li>
          </ul>
          <p v-else class="text-[12px] text-[var(--text-muted)]">暂未挂载关联任务。</p>
        </article>
      </section>

      <!-- Tab 3: Lightweight CSS Grid Timeline -->
      <section v-else-if="activeTab === 'timeline'" class="space-y-4">
        <div class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-4">
          <div class="mb-3 flex items-center justify-between">
            <h2 class="text-sm font-semibold text-[var(--text-primary)]">规划时间轴</h2>
            <span class="text-[11px] text-[var(--text-muted)]">
              展示周期跨度、里程碑目标锚点与带计划日期的任务
            </span>
          </div>

          <!-- Axis header -->
          <div class="grid grid-cols-[180px_1fr] items-center gap-3 border-b border-[var(--border-subtle)] pb-2">
            <span class="text-[11px] font-medium text-[var(--text-muted)]">规划项</span>
            <div class="relative h-5">
              <span
                v-for="(tick, idx) in timelineWindow.ticks"
                :key="idx"
                class="absolute -translate-x-1/2 font-mono text-[10px] text-[var(--text-muted)]"
                :style="{ left: tick.leftPct + '%' }"
              >
                {{ tick.label }}
              </span>
            </div>
          </div>

          <div class="relative mt-2 space-y-2">
            <!-- Cycles rows -->
            <div
              v-for="cycle in cycles"
              :key="'tl-c-' + cycle.id"
              class="grid grid-cols-[180px_1fr] items-center gap-3 py-1"
            >
              <div class="truncate text-[12px] font-medium text-[var(--text-primary)]" :title="cycle.name">
                [周期] {{ cycle.name }}
              </div>
              <div class="relative h-6 rounded bg-[var(--bg-surface-subtle)]/80">
                <div
                  v-if="timelineWindow.todayPct !== null"
                  class="pointer-events-none absolute inset-y-0 w-px bg-rose-500/70"
                  :style="{ left: timelineWindow.todayPct + '%' }"
                />
                <div
                  v-if="computeSpanPercent(timelineWindow, cycle.startDate, cycle.endDate)"
                  class="absolute top-1 h-4 rounded bg-sky-500/25 border border-sky-500/50 px-1.5 text-[10px] leading-4 text-sky-700 dark:text-sky-300 truncate"
                  :style="{
                    left: computeSpanPercent(timelineWindow, cycle.startDate, cycle.endDate)!.leftPct + '%',
                    width: computeSpanPercent(timelineWindow, cycle.startDate, cycle.endDate)!.widthPct + '%',
                  }"
                >
                  {{ cycle.doneTaskCount }}/{{ cycle.totalTaskCount }}
                </div>
              </div>
            </div>

            <!-- Milestones rows -->
            <div
              v-for="m in milestones.filter((x) => x.targetDate)"
              :key="'tl-m-' + m.id"
              class="grid grid-cols-[180px_1fr] items-center gap-3 py-1"
            >
              <div class="truncate text-[12px] text-[var(--text-primary)]" :title="m.name">
                [里程碑] {{ m.name }}
              </div>
              <div class="relative h-6 rounded bg-[var(--bg-surface-subtle)]/50">
                <div
                  v-if="timelineWindow.todayPct !== null"
                  class="pointer-events-none absolute inset-y-0 w-px bg-rose-500/70"
                  :style="{ left: timelineWindow.todayPct + '%' }"
                />
                <div
                  v-if="computeSpanPercent(timelineWindow, m.targetDate, m.targetDate)"
                  class="absolute top-1.5 size-3 -translate-x-1/2 rotate-45 border"
                  :class="m.completed ? 'border-emerald-500 bg-emerald-500' : 'border-amber-500 bg-amber-500/30'"
                  :title="`${m.name} (${m.targetDate})`"
                  :style="{
                    left: computeSpanPercent(timelineWindow, m.targetDate, m.targetDate)!.leftPct + '%',
                  }"
                />
              </div>
            </div>

            <!-- Dated tasks rows -->
            <div
              v-for="t in datedTasks.slice(0, 20)"
              :key="'tl-t-' + t.id"
              class="grid grid-cols-[180px_1fr] items-center gap-3 py-1"
            >
              <button
                type="button"
                class="truncate text-left text-[12px] text-[var(--text-secondary)] hover:text-[var(--accent)]"
                :title="t.title"
                @click="drawerTaskId = t.id"
              >
                <span class="font-mono text-[10px] text-[var(--text-muted)]">{{ t.identifier }}</span>
                {{ t.title }}
              </button>
              <div class="relative h-5 rounded bg-[var(--bg-surface-subtle)]/40">
                <div
                  v-if="timelineWindow.todayPct !== null"
                  class="pointer-events-none absolute inset-y-0 w-px bg-rose-500/70"
                  :style="{ left: timelineWindow.todayPct + '%' }"
                />
                <button
                  v-if="computeSpanPercent(timelineWindow, t.startDate, t.dueDate)"
                  type="button"
                  class="absolute top-0.5 h-4 rounded bg-violet-500/25 border border-violet-500/45 hover:bg-violet-500/40"
                  :title="`${t.title}: ${t.startDate ?? t.dueDate} ~ ${t.dueDate ?? t.startDate}`"
                  :style="{
                    left: computeSpanPercent(timelineWindow, t.startDate, t.dueDate)!.leftPct + '%',
                    width: computeSpanPercent(timelineWindow, t.startDate, t.dueDate)!.widthPct + '%',
                  }"
                  @click="drawerTaskId = t.id"
                />
              </div>
            </div>

            <p
              v-if="!cycles.length && !milestones.some((x) => x.targetDate) && !datedTasks.length"
              class="py-6 text-center text-[12px] text-[var(--text-muted)]"
            >
              暂无带日期的周期、里程碑或任务。为任务设置开始/截止日期或创建周期后将在此呈现时间轴。
            </p>
          </div>
        </div>
      </section>

      <!-- Tab 4: Review Queue -->
      <section v-else class="space-y-4">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="flex items-center gap-2">
            <button
              type="button"
              class="rounded-md border px-2.5 py-1 text-[12px] max-md:min-h-11"
              :class="reviewDueOnly ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)]' : 'border-[var(--border-subtle)] text-[var(--text-secondary)]'"
              @click="reviewDueOnly = true"
            >
              今日及已到期 ({{ today }})
            </button>
            <button
              type="button"
              class="rounded-md border px-2.5 py-1 text-[12px] max-md:min-h-11"
              :class="!reviewDueOnly ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--accent)]' : 'border-[var(--border-subtle)] text-[var(--text-secondary)]'"
              @click="reviewDueOnly = false"
            >
              全部近期复习
            </button>
          </div>
          <span class="text-[11px] text-[var(--text-muted)]">
            主动回看，无弹窗打扰；点击条目可进入对应任务或知识板块继续记一次复习。
          </span>
        </div>

        <p v-if="reviewsQuery.isLoading.value" class="text-[13px] text-[var(--text-muted)]">正在加载复习记录…</p>
        <div
          v-else-if="!reviews.length"
          class="rounded-lg border border-dashed border-[var(--border-subtle)] p-6 text-center text-[13px] text-[var(--text-muted)]"
        >
          {{ reviewDueOnly ? '今日暂无到期可温习的记录，节奏很从容。' : '暂无复习记录，可在任务详情或知识板块中记录你的费曼复述。' }}
        </div>

        <ul v-else class="space-y-2.5">
          <li
            v-for="item in reviews"
            :key="item.id"
            class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3.5"
          >
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex flex-wrap items-center gap-2">
                <span
                  class="rounded-full border px-2 py-0.5 text-[11px] font-medium"
                  :class="reviewOutcomeClass(item.outcome)"
                >
                  {{ REVIEW_OUTCOME_META[item.outcome].label }}
                </span>
                <button
                  v-if="item.taskId"
                  type="button"
                  class="text-[13px] font-medium text-[var(--text-primary)] hover:text-[var(--accent)] max-md:min-h-11"
                  @click="drawerTaskId = item.taskId"
                >
                  <span v-if="item.taskIssueKey" class="mr-1 font-mono text-[11px] text-[var(--text-muted)]">{{ item.taskIssueKey }}</span>
                  {{ item.taskTitle ?? '查看任务' }}
                </button>
                <button
                  v-else-if="item.nodeId"
                  type="button"
                  class="text-[13px] font-medium text-[var(--text-primary)] hover:text-[var(--accent)] max-md:min-h-11"
                  @click="router.push({ name: 'node', params: { nodeId: item.nodeId } })"
                >
                  [板块] {{ item.nodeName ?? '查看知识板块' }}
                </button>
                <span
                  v-if="item.nextReviewDate"
                  class="rounded bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
                >
                  计划温习：{{ item.nextReviewDate }}
                </span>
              </div>
              <button
                type="button"
                v-if="!readOnly" aria-label="删除复习记录"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="deleteConfirm = { kind: 'review', item }"
              >
                <Trash2 class="size-3.5" />
              </button>
            </div>
            <p v-if="item.note" class="mt-2 whitespace-pre-wrap text-[12px] leading-relaxed text-[var(--text-secondary)]">
              {{ item.note }}
            </p>
          </li>
        </ul>
      </section>
    </div>

    <!-- Modal 1: Create / Edit Learning Cycle -->
    <BaseModal
      :open="cycleFormOpen"
      :busy="cycleFormBusy"
      size="md"
      :title="editingCycleId ? '编辑学习周期' : '新建学习周期'"
      subtitle="周期仅做横向时间推进规划，不改变任何任务的主归属板块。"
      @close="cycleFormOpen = false"
    >
      <form class="space-y-3.5" @submit.prevent="submitCycleForm" @keydown="onCycleFormKeydown">
        <label class="block space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">周期名称</span>
          <input
            ref="cycleNameInput"
            v-model="cycleForm.name"
            required
            maxlength="120"
            placeholder="例如：W49 编译原理前端冲刺"
            class="wb-field w-full text-xs"
          />
        </label>

        <div class="space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">周期状态</span>
          <div class="flex flex-wrap gap-1.5" role="radiogroup" aria-label="周期状态">
            <button
              v-for="st in (['active', 'upcoming', 'completed'] as const)"
              :key="st"
              type="button"
              role="radio"
              :aria-checked="cycleForm.status === st"
              class="rounded-full border px-3 py-1 text-xs font-medium transition-colors"
              :class="cycleForm.status === st ? cycleStatusClass(st) : 'border-[var(--border-subtle)] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]'"
              @click="cycleForm.status = st"
            >
              {{ CYCLE_STATUS_META[st].label }}
            </button>
          </div>
        </div>

        <div class="grid gap-3 sm:grid-cols-2">
          <label class="block space-y-1 text-xs">
            <span class="font-medium text-[var(--text-secondary)]">开始日期</span>
            <input
              v-model="cycleForm.startDate"
              type="date"
              required
              class="wb-field w-full text-xs"
            />
          </label>
          <label class="block space-y-1 text-xs">
            <span class="font-medium text-[var(--text-secondary)]">结束日期</span>
            <input
              v-model="cycleForm.endDate"
              type="date"
              required
              class="wb-field w-full text-xs"
            />
          </label>
        </div>

        <label class="block space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">周期目标（可选）</span>
          <textarea
            v-model="cycleForm.goal"
            rows="3"
            placeholder="本周期希望推进的核心学习产出…"
            class="wb-field w-full text-xs"
          />
        </label>

        <div class="flex items-center justify-between gap-2 pt-1">
          <span class="text-[11px] text-[var(--text-muted)]">支持 ⌘↵ / Ctrl+Enter 快捷保存</span>
          <div class="flex items-center gap-2">
            <button type="button" class="wb-button" :disabled="cycleFormBusy" @click="cycleFormOpen = false">
              取消
            </button>
            <button type="submit" class="wb-button wb-primary" :disabled="!cycleForm.name.trim() || cycleFormBusy">
              {{ cycleFormBusy ? '保存中…' : '保存周期' }}
            </button>
          </div>
        </div>
      </form>
    </BaseModal>

    <!-- Modal 2: Create / Edit Milestone -->
    <BaseModal
      :open="milestoneFormOpen"
      :busy="milestoneFormBusy"
      size="md"
      :title="editingMilestoneId ? '编辑阶段里程碑' : '新建阶段里程碑'"
      subtitle="里程碑不会随任务完成自动结清，需由你人工复核确认达成。"
      @close="milestoneFormOpen = false"
    >
      <form class="space-y-3.5" @submit.prevent="submitMilestoneForm" @keydown="onMilestoneFormKeydown">
        <div class="grid gap-3 sm:grid-cols-2">
          <label class="block space-y-1 text-xs sm:col-span-2">
            <span class="font-medium text-[var(--text-secondary)]">里程碑名称</span>
            <input
              ref="milestoneNameInput"
              v-model="milestoneForm.name"
              required
              maxlength="120"
              placeholder="例如：独立手写 Raft 共识核心模块"
              class="wb-field w-full text-xs"
            />
          </label>
          <label class="block space-y-1 text-xs sm:col-span-2">
            <span class="font-medium text-[var(--text-secondary)]">目标日期（可选）</span>
            <input
              v-model="milestoneForm.targetDate"
              type="date"
              class="wb-field w-full text-xs"
            />
          </label>
        </div>

        <label class="block space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">验收标准 / 说明（可选）</span>
          <textarea
            v-model="milestoneForm.description"
            rows="3"
            placeholder="明确需要人工复核的学习产出或验收条件…"
            class="wb-field w-full text-xs"
          />
        </label>

        <div class="flex items-center justify-between gap-2 pt-1">
          <span class="text-[11px] text-[var(--text-muted)]">支持 ⌘↵ / Ctrl+Enter 快捷保存</span>
          <div class="flex items-center gap-2">
            <button type="button" class="wb-button" :disabled="milestoneFormBusy" @click="milestoneFormOpen = false">
              取消
            </button>
            <button type="submit" class="wb-button wb-primary" :disabled="!milestoneForm.name.trim() || milestoneFormBusy">
              {{ milestoneFormBusy ? '保存中…' : '保存里程碑' }}
            </button>
          </div>
        </div>
      </form>
    </BaseModal>

    <!-- Modal 3: Searchable Multi-Select Task Attacher (Cycle & Milestone) -->
    <BaseModal
      :open="Boolean(attachTarget)"
      :busy="attachBusy"
      size="lg"
      :title="attachTarget?.kind === 'cycle' ? `挂载任务到周期 · ${attachTarget.name}` : `挂载任务到里程碑 · ${attachTarget?.name ?? ''}`"
      subtitle="支持按任务编号、标题或所属板块名实时检索，可多选批量挂载（不改变原任务所属板块）。"
      @close="attachTarget = null"
    >
      <div class="space-y-3" @keydown="onAttachKeydown">
        <div class="flex items-center gap-2">
          <div class="relative flex-1">
            <Search class="pointer-events-none absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-[var(--text-muted)]" />
            <input
              ref="attachSearchInput"
              v-model="attachQuery"
              type="search"
              aria-label="搜索待挂载任务"
              placeholder="按任务编号 LOS-xx、标题或板块名过滤…"
              class="wb-field w-full pl-8 text-xs"
            />
          </div>
          <button
            v-if="attachCandidates.length"
            type="button"
            class="wb-button wb-outlined shrink-0"
            @click="toggleSelectAllFiltered"
          >
            {{ allFilteredSelected ? '取消全选' : `全选当前 (${attachCandidates.length})` }}
          </button>
        </div>

        <ul
          v-if="attachCandidates.length"
          class="max-h-72 divide-y divide-[var(--border-subtle)] overflow-y-auto rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]"
        >
          <li v-for="t in attachCandidates" :key="t.id">
            <label class="flex cursor-pointer items-center gap-2.5 px-3 py-2 text-xs hover:bg-[var(--bg-surface-hover)]">
              <input
                type="checkbox"
                :checked="selectedAttachIds.has(t.id)"
                class="shrink-0"
                @change="toggleAttachSelection(t.id)"
              />
              <span class="shrink-0 font-mono text-[11px] text-[var(--text-muted)]">{{ t.identifier }}</span>
              <span class="min-w-0 flex-1 truncate font-medium text-[var(--text-primary)]">{{ t.title }}</span>
              <span
                v-if="t.nodeId && nodeNameMap.get(t.nodeId)"
                class="shrink-0 rounded bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-muted)]"
              >
                {{ nodeNameMap.get(t.nodeId) }}
              </span>
              <span
                v-if="statusMap.get(t.statusId)"
                class="shrink-0 rounded border border-[var(--border-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-secondary)]"
              >
                {{ statusMap.get(t.statusId)?.name }}
              </span>
            </label>
          </li>
        </ul>
        <p v-else class="rounded-lg border border-dashed border-[var(--border-subtle)] py-6 text-center text-xs text-[var(--text-muted)]">
          {{ attachQuery.trim() ? '未找到匹配的可挂载任务' : '空间内所有有效任务均已挂载到此规划项' }}
        </p>

        <div class="flex items-center justify-between gap-2 pt-1">
          <span class="text-xs text-[var(--text-secondary)]">
            已选 <strong class="font-mono text-[var(--text-primary)]">{{ selectedAttachIds.size }}</strong> 项任务
          </span>
          <div class="flex items-center gap-2">
            <button type="button" class="wb-button" :disabled="attachBusy" @click="attachTarget = null">
              取消
            </button>
            <button
              type="button"
              class="wb-button wb-primary"
              :disabled="!selectedAttachIds.size || attachBusy"
              @click="submitAttachTasks"
            >
              <Check class="size-3.5" />
              {{ attachBusy ? '挂载中…' : `批量挂载 (${selectedAttachIds.size})` }}
            </button>
          </div>
        </div>
      </div>
    </BaseModal>

    <!-- Modal 4: Cycle Rollover -->
    <BaseModal
      :open="Boolean(rolloverSource)"
      :busy="rolloverCycleMut.isPending.value"
      size="md"
      :title="`Rollover 周期结转 · ${rolloverSource?.name ?? ''}`"
      subtitle="将当前周期尚未完成的任务批量结转到目标周期，已完成任务保持留在原周期记录。"
      @close="rolloverSource = null"
    >
      <div v-if="rolloverSource" class="space-y-4">
        <div class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2.5 text-xs">
          <span class="text-[var(--text-secondary)]">当前周期未完成任务预览：</span>
          <strong class="font-mono text-[var(--text-primary)]">{{ rolloverIncompleteCount }} 项</strong>
          <span class="ml-1 text-[var(--text-muted)]">（总计 {{ rolloverSource.totalTaskCount }} 项，已完成 {{ rolloverSource.doneTaskCount }} 项）</span>
        </div>

        <div class="space-y-1.5">
          <span class="block text-xs font-medium text-[var(--text-secondary)]">选择目标周期</span>
          <div class="max-h-52 space-y-1.5 overflow-y-auto" role="radiogroup" aria-label="选择目标周期">
            <button
              v-for="other in rolloverTargetCycles"
              :key="other.id"
              type="button"
              role="radio"
              :aria-checked="rolloverTargetId === other.id"
              class="flex w-full items-center justify-between gap-2 rounded-lg border px-3 py-2 text-left text-xs transition-colors"
              :class="rolloverTargetId === other.id
                ? 'border-[var(--accent)] bg-[var(--accent-soft)] text-[var(--text-primary)]'
                : 'border-[var(--border-subtle)] bg-[var(--bg-surface)] text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]'"
              @click="rolloverTargetId = other.id"
            >
              <div class="min-w-0">
                <div class="truncate font-medium text-[var(--text-primary)]">{{ other.name }}</div>
                <div class="font-mono text-[11px] text-[var(--text-muted)]">{{ other.startDate }} → {{ other.endDate }}</div>
              </div>
              <span
                class="shrink-0 rounded-full border px-2 py-0.5 text-[10px] font-medium"
                :class="cycleStatusClass(other.status)"
              >
                {{ CYCLE_STATUS_META[other.status].label }}
              </span>
            </button>
          </div>
        </div>

        <label class="flex cursor-pointer items-center gap-2 text-xs text-[var(--text-secondary)]">
          <input v-model="rolloverMarkCompleted" type="checkbox" />
          <span>同时将原周期「{{ rolloverSource.name }}」标为已结束</span>
        </label>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="wb-button"
            :disabled="rolloverCycleMut.isPending.value"
            @click="rolloverSource = null"
          >
            取消
          </button>
          <button
            type="button"
            class="wb-button wb-primary"
            :disabled="!rolloverTargetId || rolloverCycleMut.isPending.value"
            @click="submitRolloverCycle"
          >
            <ArrowRightLeft class="size-3.5" />
            {{ rolloverCycleMut.isPending.value ? '结转中…' : '确认结转' }}
          </button>
        </div>
      </div>
    </BaseModal>

    <!-- Modal 5: Delete Confirmation (Cycle / Milestone / Review) -->
    <BaseModal
      :open="Boolean(deleteConfirm)"
      :busy="deleteBusy"
      size="sm"
      :title="deleteModalTitle"
      @close="deleteConfirm = null"
    >
      <div v-if="deleteConfirm" class="space-y-4 text-xs">
        <p v-if="deleteConfirm.kind === 'cycle'" class="leading-relaxed text-[var(--text-secondary)]">
          确定删除学习周期「<strong class="text-[var(--text-primary)]">{{ deleteConfirm.item.name }}</strong>」吗？
          <span class="mt-1 block text-[var(--text-muted)]">仅移除该周期规划容器，不会删除或改动任何已挂载的原任务。</span>
        </p>
        <p v-else-if="deleteConfirm.kind === 'milestone'" class="leading-relaxed text-[var(--text-secondary)]">
          确定删除阶段里程碑「<strong class="text-[var(--text-primary)]">{{ deleteConfirm.item.name }}</strong>」吗？
          <span class="mt-1 block text-[var(--text-muted)]">仅移除该里程碑容器，不会删除或改动任何关联的原任务。</span>
        </p>
        <p v-else class="leading-relaxed text-[var(--text-secondary)]">
          确定删除这条费曼复习记录吗？
          <span class="mt-1 block text-[var(--text-muted)]">删除后该条复述笔记无法恢复，但不会影响原任务的完成状态。</span>
        </p>

        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" :disabled="deleteBusy" @click="deleteConfirm = null">
            取消
          </button>
          <button
            type="button"
            class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
            :disabled="deleteBusy"
            @click="confirmDelete"
          >
            {{ deleteBusy ? '删除中…' : '确认删除' }}
          </button>
        </div>
      </div>
    </BaseModal>

    <TaskDetailDrawer
      v-if="workspaceId && drawerTaskId"
      :workspace-id="workspaceId"
      :task-id="drawerTaskId"
      :statuses="statuses"
      :nodes="flatNodes"
      @close="drawerTaskId = null"
      @select-task="(id) => { drawerTaskId = id }"
    />
  </div>
</template>
