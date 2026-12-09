<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import {
  ArrowRightLeft,
  BookOpenCheck,
  CalendarRange,
  CheckCircle2,
  Circle,
  Flag,
  GanttChart,
  Plus,
  Trash2,
  Unlink,
} from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useAllWorkflowStatusesQuery, useKnowledgeTreeQuery, useTasksQuery } from '@/api/queries'
import type {
  CycleStatus,
  LearningCycleResponse,
  LearningMilestoneResponse,
  ReviewOutcome,
  UUID,
} from '@/api/types'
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

const router = useRouter()
const store = useWorkbenchStore()
const drawerTaskId = useTaskPanel()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const activeTab = ref<PlanningTab>('cycles')
const reviewDueOnly = ref(true)
const today = todayIsoDate()

const cyclesQuery = useCyclesQuery(workspaceId)
const milestonesQuery = useMilestonesQuery(workspaceId)
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const statusesQuery = useAllWorkflowStatusesQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const statuses = computed(() => statusesQuery.data.value ?? [])
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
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

// ---- Cycle form state ----
const cycleFormOpen = ref(false)
const editingCycleId = ref<UUID | null>(null)
const editingCycleVersion = ref<number | undefined>(undefined)
const cycleForm = reactive({
  name: '',
  goal: '',
  startDate: today,
  endDate: addDaysIsoDate(today, 13),
  status: 'active' as CycleStatus,
})

function openCreateCycle() {
  editingCycleId.value = null
  editingCycleVersion.value = undefined
  cycleForm.name = ''
  cycleForm.goal = ''
  cycleForm.startDate = today
  cycleForm.endDate = addDaysIsoDate(today, 13)
  cycleForm.status = 'active'
  cycleFormOpen.value = true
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
}

async function submitCycleForm() {
  if (!workspaceId.value || !cycleForm.name.trim()) return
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

async function handleDeleteCycle(cycle: LearningCycleResponse) {
  if (!workspaceId.value) return
  try {
    await deleteCycleMut.mutateAsync({ workspaceId: workspaceId.value, cycleId: cycle.id })
    store.pushToast(`已删除周期「${cycle.name}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// ---- Cycle task picker & rollover ----
const cycleAttachOpenId = ref<UUID | null>(null)
const cycleTaskPick = ref<UUID>('')
const rolloverOpenId = ref<UUID | null>(null)
const rolloverTargetId = ref<UUID>('')
const rolloverMarkCompleted = ref(true)

async function handleAttachTaskToCycle(cycleId: UUID) {
  if (!workspaceId.value || !cycleTaskPick.value) return
  try {
    await attachCycleTasksMut.mutateAsync({
      workspaceId: workspaceId.value,
      cycleId,
      payload: { taskIds: [cycleTaskPick.value] },
    })
    cycleTaskPick.value = ''
    store.pushToast('已挂载任务到周期', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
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

async function handleRolloverCycle(sourceCycleId: UUID) {
  if (!workspaceId.value || !rolloverTargetId.value) return
  try {
    const res = await rolloverCycleMut.mutateAsync({
      workspaceId: workspaceId.value,
      cycleId: sourceCycleId,
      payload: {
        targetCycleId: rolloverTargetId.value,
        markSourceCompleted: rolloverMarkCompleted.value,
      },
    })
    rolloverOpenId.value = null
    rolloverTargetId.value = ''
    store.pushToast(`已结转 ${res.rolledOverCount} 项未完成任务到目标周期`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// ---- Milestone form state ----
const milestoneFormOpen = ref(false)
const editingMilestoneId = ref<UUID | null>(null)
const editingMilestoneVersion = ref<number | undefined>(undefined)
const milestoneForm = reactive({
  name: '',
  description: '',
  targetDate: '',
  sort: 0,
})
const milestoneAttachOpenId = ref<UUID | null>(null)
const milestoneTaskPick = ref<UUID>('')

function openCreateMilestone() {
  editingMilestoneId.value = null
  editingMilestoneVersion.value = undefined
  milestoneForm.name = ''
  milestoneForm.description = ''
  milestoneForm.targetDate = ''
  milestoneForm.sort = milestones.value.length * 10
  milestoneFormOpen.value = true
}

function openEditMilestone(m: LearningMilestoneResponse) {
  editingMilestoneId.value = m.id
  editingMilestoneVersion.value = m.version
  milestoneForm.name = m.name
  milestoneForm.description = m.description ?? ''
  milestoneForm.targetDate = m.targetDate ?? ''
  milestoneForm.sort = m.sort
  milestoneFormOpen.value = true
}

async function submitMilestoneForm() {
  if (!workspaceId.value || !milestoneForm.name.trim()) return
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

async function handleDeleteMilestone(m: LearningMilestoneResponse) {
  if (!workspaceId.value) return
  try {
    await deleteMilestoneMut.mutateAsync({ workspaceId: workspaceId.value, milestoneId: m.id })
    store.pushToast(`已删除里程碑「${m.name}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAttachTaskToMilestone(milestoneId: UUID) {
  if (!workspaceId.value || !milestoneTaskPick.value) return
  try {
    await attachMilestoneTasksMut.mutateAsync({
      workspaceId: workspaceId.value,
      milestoneId,
      payload: { taskIds: [milestoneTaskPick.value] },
    })
    milestoneTaskPick.value = ''
    store.pushToast('已挂载任务到里程碑', 'success')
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

async function handleDeleteReview(reviewId: UUID) {
  if (!workspaceId.value) return
  try {
    await deleteReviewMut.mutateAsync({ workspaceId: workspaceId.value, reviewId })
    store.pushToast('已删除复习记录', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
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

function availableTasksFor(attachedIds: Set<UUID>) {
  return workspaceTasks.value.filter((t) => !attachedIds.has(t.id))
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
            v-if="activeTab === 'cycles'"
            type="button"
            class="inline-flex items-center gap-1.5 rounded-md bg-[var(--accent)] px-3 py-1.5 text-[12px] font-medium text-white"
            @click="openCreateCycle"
          >
            <Plus class="size-3.5" /> 新建周期
          </button>
          <button
            v-else-if="activeTab === 'milestones'"
            type="button"
            class="inline-flex items-center gap-1.5 rounded-md bg-[var(--accent)] px-3 py-1.5 text-[12px] font-medium text-white"
            @click="openCreateMilestone"
          >
            <Plus class="size-3.5" /> 新建里程碑
          </button>
        </div>
      </header>

      <!-- Tabs -->
      <nav class="flex flex-wrap gap-1 border-b border-[var(--border)] pb-2" aria-label="规划视图切换">
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors"
          :class="activeTab === 'cycles' ? 'bg-[var(--surface-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'cycles'"
        >
          <CalendarRange class="size-4" />
          周期与冲刺
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ cycles.length }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors"
          :class="activeTab === 'milestones' ? 'bg-[var(--surface-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'milestones'"
        >
          <Flag class="size-4" />
          阶段里程碑
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ milestones.length }}</span>
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors"
          :class="activeTab === 'timeline' ? 'bg-[var(--surface-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'timeline'"
        >
          <GanttChart class="size-4" />
          时间轴
        </button>
        <button
          type="button"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-[13px] font-medium transition-colors"
          :class="activeTab === 'reviews' ? 'bg-[var(--surface-elevated)] text-[var(--text-primary)]' : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'reviews'"
        >
          <BookOpenCheck class="size-4" />
          待温习回顾
          <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ reviews.length }}</span>
        </button>
      </nav>

      <!-- Tab 1: Cycles & Sprints -->
      <section v-if="activeTab === 'cycles'" class="space-y-4">
        <form
          v-if="cycleFormOpen"
          class="space-y-3 rounded-lg border border-[var(--border)] bg-[var(--surface-elevated)] p-4"
          @submit.prevent="submitCycleForm"
        >
          <h2 class="text-sm font-semibold text-[var(--text-primary)]">
            {{ editingCycleId ? '编辑学习周期' : '新建学习周期' }}
          </h2>
          <div class="grid gap-3 sm:grid-cols-2">
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">周期名称</span>
              <input
                v-model="cycleForm.name"
                required
                maxlength="120"
                placeholder="例如：W49 编译原理前端冲刺"
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              />
            </label>
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">状态</span>
              <select
                v-model="cycleForm.status"
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              >
                <option value="active">进行中 (active)</option>
                <option value="upcoming">待开启 (upcoming)</option>
                <option value="completed">已结束 (completed)</option>
              </select>
            </label>
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">开始日期</span>
              <input
                v-model="cycleForm.startDate"
                type="date"
                required
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              />
            </label>
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">结束日期</span>
              <input
                v-model="cycleForm.endDate"
                type="date"
                required
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              />
            </label>
          </div>
          <label class="block space-y-1 text-[12px]">
            <span class="text-[var(--text-secondary)]">周期目标（可选）</span>
            <textarea
              v-model="cycleForm.goal"
              rows="2"
              placeholder="本周期希望推进的核心学习产出…"
              class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
            />
          </label>
          <div class="flex justify-end gap-2">
            <button
              type="button"
              class="rounded-md px-3 py-1.5 text-[12px] text-[var(--text-secondary)]"
              @click="cycleFormOpen = false"
            >
              取消
            </button>
            <button
              type="submit"
              class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-[12px] font-medium text-white"
            >
              保存周期
            </button>
          </div>
        </form>

        <p v-if="cyclesQuery.isLoading.value" class="text-[13px] text-[var(--text-muted)]">正在加载周期…</p>
        <div v-else-if="!cycles.length" class="rounded-lg border border-dashed border-[var(--border)] p-6 text-center text-[13px] text-[var(--text-muted)]">
          暂无学习周期。点击右上角「新建周期」规划未来 1~2 周的跨板块推进重点。
        </div>

        <article
          v-for="cycle in cycles"
          :key="cycle.id"
          class="space-y-3 rounded-lg border border-[var(--border)] bg-[var(--surface)] p-4"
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
                class="rounded border border-[var(--border)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="cycleAttachOpenId = cycleAttachOpenId === cycle.id ? null : cycle.id"
              >
                + 挂载任务
              </button>
              <button
                v-if="cycles.length > 1"
                type="button"
                class="inline-flex items-center gap-1 rounded border border-[var(--border)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="rolloverOpenId = rolloverOpenId === cycle.id ? null : cycle.id"
              >
                <ArrowRightLeft class="size-3" /> Rollover 结转
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="openEditCycle(cycle)"
              >
                编辑
              </button>
              <button
                type="button"
                aria-label="删除周期"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="handleDeleteCycle(cycle)"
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
            <div class="h-1.5 overflow-hidden rounded-full bg-[var(--surface-elevated)]">
              <div
                class="h-full rounded-full bg-[var(--accent)] transition-all"
                :style="{ width: progressPercent(cycle.doneTaskCount, cycle.totalTaskCount) + '%' }"
              />
            </div>
          </div>

          <!-- Attach task inline picker -->
          <div
            v-if="cycleAttachOpenId === cycle.id"
            class="flex flex-wrap items-center gap-2 rounded-md border border-[var(--border)] bg-[var(--surface-elevated)] p-2.5"
          >
            <select
              v-model="cycleTaskPick"
              class="min-w-[220px] flex-1 rounded border border-[var(--border)] bg-[var(--surface)] px-2 py-1 text-[12px] text-[var(--text-primary)]"
            >
              <option value="">选择空间内任务挂载到此周期…</option>
              <option
                v-for="t in availableTasksFor(new Set(cycle.tasks.map((x) => x.id)))"
                :key="t.id"
                :value="t.id"
              >
                {{ t.identifier }} · {{ t.title }}
              </option>
            </select>
            <button
              type="button"
              :disabled="!cycleTaskPick"
              class="rounded bg-[var(--accent)] px-2.5 py-1 text-[12px] font-medium text-white disabled:opacity-50"
              @click="handleAttachTaskToCycle(cycle.id)"
            >
              挂载
            </button>
          </div>

          <!-- Rollover panel -->
          <div
            v-if="rolloverOpenId === cycle.id"
            class="flex flex-wrap items-center gap-2.5 rounded-md border border-[var(--border)] bg-[var(--surface-elevated)] p-2.5 text-[12px]"
          >
            <span class="text-[var(--text-secondary)]">将未完成任务结转至：</span>
            <select
              v-model="rolloverTargetId"
              class="rounded border border-[var(--border)] bg-[var(--surface)] px-2 py-1 text-[var(--text-primary)]"
            >
              <option value="">选择目标周期…</option>
              <option v-for="other in cycles.filter((c) => c.id !== cycle.id)" :key="other.id" :value="other.id">
                {{ other.name }} ({{ other.startDate }})
              </option>
            </select>
            <label class="inline-flex items-center gap-1.5 text-[11px] text-[var(--text-secondary)]">
              <input v-model="rolloverMarkCompleted" type="checkbox" />
              同时将原周期标为已结束
            </label>
            <button
              type="button"
              :disabled="!rolloverTargetId"
              class="rounded bg-[var(--accent)] px-2.5 py-1 text-[12px] font-medium text-white disabled:opacity-50"
              @click="handleRolloverCycle(cycle.id)"
            >
              确认结转
            </button>
          </div>

          <!-- Attached tasks -->
          <ul v-if="cycle.tasks.length" class="divide-y divide-[var(--border)] rounded-md border border-[var(--border)]">
            <li
              v-for="t in cycle.tasks"
              :key="t.id"
              class="flex items-center justify-between gap-2 px-3 py-2 text-[12px] hover:bg-[var(--surface-elevated)]/60"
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
                <span v-if="t.nodeName" class="shrink-0 rounded bg-[var(--surface-elevated)] px-1.5 py-0.5 text-[10px] text-[var(--text-muted)]">
                  {{ t.nodeName }}
                </span>
                <span class="shrink-0 rounded border border-[var(--border)] px-1.5 py-0.5 text-[10px] text-[var(--text-secondary)]">
                  {{ t.statusName }}
                </span>
              </button>
              <button
                type="button"
                aria-label="移出周期"
                title="移出周期（不删除原任务）"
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
        <form
          v-if="milestoneFormOpen"
          class="space-y-3 rounded-lg border border-[var(--border)] bg-[var(--surface-elevated)] p-4"
          @submit.prevent="submitMilestoneForm"
        >
          <h2 class="text-sm font-semibold text-[var(--text-primary)]">
            {{ editingMilestoneId ? '编辑阶段里程碑' : '新建阶段里程碑' }}
          </h2>
          <div class="grid gap-3 sm:grid-cols-2">
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">里程碑名称</span>
              <input
                v-model="milestoneForm.name"
                required
                maxlength="120"
                placeholder="例如：独立手写 Raft 共识核心模块"
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              />
            </label>
            <label class="block space-y-1 text-[12px]">
              <span class="text-[var(--text-secondary)]">目标日期（可选）</span>
              <input
                v-model="milestoneForm.targetDate"
                type="date"
                class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
              />
            </label>
          </div>
          <label class="block space-y-1 text-[12px]">
            <span class="text-[var(--text-secondary)]">验收标准 / 说明（可选）</span>
            <textarea
              v-model="milestoneForm.description"
              rows="2"
              placeholder="明确需要人工复核的学习产出或验收条件…"
              class="w-full rounded-md border border-[var(--border)] bg-[var(--surface)] px-2.5 py-1.5 text-[var(--text-primary)]"
            />
          </label>
          <div class="flex justify-end gap-2">
            <button
              type="button"
              class="rounded-md px-3 py-1.5 text-[12px] text-[var(--text-secondary)]"
              @click="milestoneFormOpen = false"
            >
              取消
            </button>
            <button
              type="submit"
              class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-[12px] font-medium text-white"
            >
              保存里程碑
            </button>
          </div>
        </form>

        <p v-if="milestonesQuery.isLoading.value" class="text-[13px] text-[var(--text-muted)]">正在加载里程碑…</p>
        <div v-else-if="!milestones.length" class="rounded-lg border border-dashed border-[var(--border)] p-6 text-center text-[13px] text-[var(--text-muted)]">
          暂无阶段里程碑。里程碑用于标记跨板块的关键学习节点，需由你人工确认达成。
        </div>

        <article
          v-for="m in milestones"
          :key="m.id"
          class="space-y-3 rounded-lg border border-[var(--border)] bg-[var(--surface)] p-4"
        >
          <div class="flex flex-wrap items-start justify-between gap-3">
            <div class="space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <h3 class="text-sm font-semibold text-[var(--text-primary)]">{{ m.name }}</h3>
                <span
                  v-if="m.targetDate"
                  class="rounded bg-[var(--surface-elevated)] px-2 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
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
                  : 'border-[var(--border)] bg-[var(--surface-elevated)] text-[var(--text-primary)] hover:border-[var(--accent)]'"
                @click="toggleMilestoneCompleted(m)"
              >
                <CheckCircle2 v-if="m.completed" class="size-3.5" />
                <Circle v-else class="size-3.5" />
                {{ m.completed ? '取消达成确认' : '确认达成里程碑' }}
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="milestoneAttachOpenId = milestoneAttachOpenId === m.id ? null : m.id"
              >
                + 挂载任务
              </button>
              <button
                type="button"
                class="rounded border border-[var(--border)] px-2 py-1 text-[11px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="openEditMilestone(m)"
              >
                编辑
              </button>
              <button
                type="button"
                aria-label="删除里程碑"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="handleDeleteMilestone(m)"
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
            <div class="h-1.5 overflow-hidden rounded-full bg-[var(--surface-elevated)]">
              <div
                class="h-full rounded-full bg-emerald-500 transition-all"
                :style="{ width: progressPercent(m.doneTaskCount, m.totalTaskCount) + '%' }"
              />
            </div>
          </div>

          <div
            v-if="milestoneAttachOpenId === m.id"
            class="flex flex-wrap items-center gap-2 rounded-md border border-[var(--border)] bg-[var(--surface-elevated)] p-2.5"
          >
            <select
              v-model="milestoneTaskPick"
              class="min-w-[220px] flex-1 rounded border border-[var(--border)] bg-[var(--surface)] px-2 py-1 text-[12px] text-[var(--text-primary)]"
            >
              <option value="">选择空间内任务挂载到此里程碑…</option>
              <option
                v-for="t in availableTasksFor(new Set(m.tasks.map((x) => x.id)))"
                :key="t.id"
                :value="t.id"
              >
                {{ t.identifier }} · {{ t.title }}
              </option>
            </select>
            <button
              type="button"
              :disabled="!milestoneTaskPick"
              class="rounded bg-[var(--accent)] px-2.5 py-1 text-[12px] font-medium text-white disabled:opacity-50"
              @click="handleAttachTaskToMilestone(m.id)"
            >
              挂载
            </button>
          </div>

          <ul v-if="m.tasks.length" class="divide-y divide-[var(--border)] rounded-md border border-[var(--border)]">
            <li
              v-for="t in m.tasks"
              :key="t.id"
              class="flex items-center justify-between gap-2 px-3 py-2 text-[12px] hover:bg-[var(--surface-elevated)]/60"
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
                <span class="shrink-0 rounded border border-[var(--border)] px-1.5 py-0.5 text-[10px] text-[var(--text-secondary)]">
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
        <div class="rounded-lg border border-[var(--border)] bg-[var(--surface)] p-4">
          <div class="mb-3 flex items-center justify-between">
            <h2 class="text-sm font-semibold text-[var(--text-primary)]">规划时间轴</h2>
            <span class="text-[11px] text-[var(--text-muted)]">
              展示周期跨度、里程碑目标锚点与带计划日期的任务
            </span>
          </div>

          <!-- Axis header -->
          <div class="grid grid-cols-[180px_1fr] items-center gap-3 border-b border-[var(--border)] pb-2">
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
              <div class="relative h-6 rounded bg-[var(--surface-elevated)]/60">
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
              <div class="relative h-6 rounded bg-[var(--surface-elevated)]/40">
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
              <div class="relative h-5 rounded bg-[var(--surface-elevated)]/30">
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
              class="rounded-md border px-2.5 py-1 text-[12px]"
              :class="reviewDueOnly ? 'border-[var(--accent)] bg-[var(--accent)]/10 text-[var(--accent)]' : 'border-[var(--border)] text-[var(--text-secondary)]'"
              @click="reviewDueOnly = true"
            >
              今日及已到期 ({{ today }})
            </button>
            <button
              type="button"
              class="rounded-md border px-2.5 py-1 text-[12px]"
              :class="!reviewDueOnly ? 'border-[var(--accent)] bg-[var(--accent)]/10 text-[var(--accent)]' : 'border-[var(--border)] text-[var(--text-secondary)]'"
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
          class="rounded-lg border border-dashed border-[var(--border)] p-6 text-center text-[13px] text-[var(--text-muted)]"
        >
          {{ reviewDueOnly ? '今日暂无到期可温习的记录，节奏很从容。' : '暂无复习记录，可在任务详情或知识板块中记录你的费曼复述。' }}
        </div>

        <ul v-else class="space-y-2.5">
          <li
            v-for="item in reviews"
            :key="item.id"
            class="rounded-lg border border-[var(--border)] bg-[var(--surface)] p-3.5"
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
                  class="text-[13px] font-medium text-[var(--text-primary)] hover:text-[var(--accent)]"
                  @click="drawerTaskId = item.taskId"
                >
                  <span v-if="item.taskIssueKey" class="mr-1 font-mono text-[11px] text-[var(--text-muted)]">{{ item.taskIssueKey }}</span>
                  {{ item.taskTitle ?? '查看任务' }}
                </button>
                <button
                  v-else-if="item.nodeId"
                  type="button"
                  class="text-[13px] font-medium text-[var(--text-primary)] hover:text-[var(--accent)]"
                  @click="router.push({ name: 'node', params: { nodeId: item.nodeId } })"
                >
                  [板块] {{ item.nodeName ?? '查看知识板块' }}
                </button>
                <span
                  v-if="item.nextReviewDate"
                  class="rounded bg-[var(--surface-elevated)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
                >
                  计划温习：{{ item.nextReviewDate }}
                </span>
              </div>
              <button
                type="button"
                aria-label="删除复习记录"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                @click="handleDeleteReview(item.id)"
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
