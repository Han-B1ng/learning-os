<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Activity, AlertTriangle, ArrowUpRight, BookOpenCheck, CalendarRange, Check, CircleDot, Clock3, Layers, ListChecks } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useAllWorkflowStatusesQuery, useKnowledgeTreeQuery, useTasksQuery, useUpdateTaskMutation, useWorkspaceGraphQuery,
} from '@/api/queries'
import type { DueReviewItem, ReviewOutcome, TaskResponse, UUID } from '@/api/types'
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import NodeGlyph from '@/modules/nodes/NodeGlyph.vue'
import NodeProgressBar from '@/modules/nodes/NodeProgressBar.vue'
import { useCreateReviewMutation, useCyclesQuery, useReviewSummaryQuery } from '@/modules/planning/queries'
import { REVIEW_OUTCOME_META } from '@/modules/planning/timelineUtils'
import { totalNodeProgress } from '@/modules/nodes/nodeProgress'
import { formatDueDate, graphColorVar, isTaskUnblocked, PRIORITY_ORDER } from '@/modules/tasks/taskGrouping'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const router = useRouter()
const store = useWorkbenchStore()
const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const { readonly: readOnly } = useWorkspaceRole(workspaceId)
const tasks = useTasksQuery(workspaceId, { includeInbox: false })
const statusQuery = useAllWorkflowStatusesQuery(workspaceId)
const tree = useKnowledgeTreeQuery(workspaceId)
const graph = useWorkspaceGraphQuery(workspaceId)
const cyclesQuery = useCyclesQuery(workspaceId)
const reviewSummaryQuery = useReviewSummaryQuery(workspaceId)
const createReview = useCreateReviewMutation()
const activeCycle = computed(() =>
  (cyclesQuery.data.value ?? []).find((c) => c.status === 'active') ?? (cyclesQuery.data.value ?? [])[0] ?? null,
)
const reviewSummary = computed(() => reviewSummaryQuery.data.value ?? null)
const dueReviewCount = computed(() =>
  (reviewSummary.value?.dueTodayCount ?? 0) + (reviewSummary.value?.overdueCount ?? 0),
)
const dueQueue = computed(() => reviewSummary.value?.dueQueue ?? [])
const reviewingKeys = ref<string[]>([])
const update = useUpdateTaskMutation()
const drawerTaskId = useTaskPanel()
const completing = ref<UUID[]>([])

const statuses = computed(() => statusQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((item) => [item.id, item.category])))
const nodes = computed(() => flattenKnowledgeTree(tree.data.value ?? []))
const graphById = computed(() => new Map(graph.data.value?.nodes.map((item) => [item.id, item])))
const graphRoots = computed(() => (graph.data.value?.nodes ?? []).filter((item) => !item.parentId))
const totals = computed(() => {
  if (graphRoots.value.length > 0) {
    return totalNodeProgress(graphRoots.value)
  }
  const fallback = {
    effectiveTaskCount: 0,
    doneCount: 0,
    inProgressCount: 0,
    reviewCount: 0,
    todoCount: 0,
    backlogCount: 0,
  }
  for (const task of tasks.data.value ?? []) {
    if (task.parentTaskId || task.archivedAt) continue
    const category = statusMap.value.get(task.statusId)
    if (category === 'canceled') continue
    fallback.effectiveTaskCount += 1
    if (category === 'done') fallback.doneCount += 1
    else if (category === 'in_progress') fallback.inProgressCount += 1
    else if (category === 'review') fallback.reviewCount += 1
    else if (category === 'todo') fallback.todoCount += 1
    else fallback.backlogCount += 1
  }
  return fallback
})
const rootAreas = computed(() => (tree.data.value ?? []).map((item) => ({
  node: item, progress: graphById.value.get(item.id),
})))
const activeTasks = computed(() => (tasks.data.value ?? []).filter((task) => {
  const category = statusMap.value.get(task.statusId)
  return !task.parentTaskId && !task.archivedAt && category !== 'done' && category !== 'canceled'
}))
const started = computed(() => activeTasks.value.filter((task) => statusMap.value.get(task.statusId) === 'in_progress'))
const due = computed(() => activeTasks.value.flatMap((task) => {
  if (!task.dueDate) return []
  return [{ task, date: formatDueDate(task.dueDate) }]
}).sort((a, b) => a.task.dueDate!.localeCompare(b.task.dueDate!)))
const dueSoon = computed(() => {
  const cutoff = new Date()
  cutoff.setDate(cutoff.getDate() + 3)
  return due.value.filter(({ task, date }) => {
    const dueAt = new Date(task.dueDate! + 'T00:00:00')
    return !date.isOverdue && dueAt <= cutoff
  })
})
const overdue = computed(() => due.value.filter((item) => item.date.isOverdue).length)
const blocked = computed(() => activeTasks.value.filter((task) => !isTaskUnblocked(task)).length)
const ready = computed(() => activeTasks.value
  .filter((task) => ['todo', 'in_progress'].includes(statusMap.value.get(task.statusId) ?? '') && isTaskUnblocked(task))
  .sort((a, b) => PRIORITY_ORDER.indexOf(a.priority) - PRIORITY_ORDER.indexOf(b.priority)))
const focusRows = computed(() => started.value.slice(0, 4).map((task) => ({ task, date: formatDueDate(task.dueDate) })))
const dueRows = computed(() => {
  const focused = new Set(focusRows.value.map(({ task }) => task.id))
  return due.value.filter(({ task }) => !focused.has(task.id)).slice(0, 4)
})
const taskOrder = computed(() => [...new Set([
  ...ready.value.slice(0, 7), ...focusRows.value.map(({ task }) => task), ...dueRows.value.map(({ task }) => task),
].map((task) => task.id))])
const recent = computed(() => {
  const latestUpdates = new Map<UUID, number>()
  for (const task of tasks.data.value ?? []) {
    if (!task.nodeId) continue
    const date = Date.parse(task.updatedAt)
    if (date > (latestUpdates.get(task.nodeId) ?? 0)) latestUpdates.set(task.nodeId, date)
  }
  return nodes.value.map(({ node }) => ({
    node, progress: graphById.value.get(node.id),
    date: Math.max(latestUpdates.get(node.id) ?? 0, Date.parse(node.updatedAt)),
  })).sort((a, b) => b.date - a.date).slice(0, 3)
})
const dateLabel = new Intl.DateTimeFormat('zh-CN', { month: 'short', day: 'numeric' })
const hasCoreData = computed(() => Boolean(tree.data.value || tasks.data.value))
const loadError = computed(() =>
  hasCoreData.value ? undefined : [tasks.error.value, statusQuery.error.value, tree.error.value].find(Boolean),
)
const busy = computed(() =>
  !hasCoreData.value && [tasks, statusQuery, tree].some((query) => query.isLoading.value),
)

async function finish(task: TaskResponse) {
  const done = statuses.value.find((status) => status.category === 'done')
  if (!done || completing.value.includes(task.id)) return
  completing.value = [...completing.value, task.id]
  try {
    await update.mutateAsync({ workspaceId: task.workspaceId, taskId: task.id,
      payload: { statusId: done.id, version: task.version } })
    store.pushToast('任务已完成', 'success')
  } catch (error) {
    store.pushToast(normalizeApiError(error).message, 'error')
  } finally {
    completing.value = completing.value.filter((id) => id !== task.id)
  }
}

async function quickReview(item: DueReviewItem, outcome: ReviewOutcome) {
  if (!workspaceId.value || readOnly.value) return
  const key = item.latestReviewId
  if (reviewingKeys.value.includes(key)) return
  reviewingKeys.value = [...reviewingKeys.value, key]
  try {
    const created = await createReview.mutateAsync({
      workspaceId: workspaceId.value,
      payload: {
        taskId: item.taskId ?? null,
        nodeId: item.taskId ? null : (item.nodeId ?? null),
        outcome,
        note: null,
        nextReviewDate: null,
      },
    })
    const nextHint = created.nextReviewDate ? ` · 下次温习 ${created.nextReviewDate}` : ''
    store.pushToast(`已标记「${REVIEW_OUTCOME_META[outcome].shortLabel}」${nextHint}`, 'success')
  } catch (error) {
    store.pushToast(normalizeApiError(error).message, 'error')
  } finally {
    reviewingKeys.value = reviewingKeys.value.filter((id) => id !== key)
  }
}

function openDueTarget(item: DueReviewItem) {
  if (item.taskId) {
    drawerTaskId.value = item.taskId
    return
  }
  if (item.nodeId) {
    void router.push({ name: 'node', params: { nodeId: item.nodeId } })
  }
}
</script>

<template>
  <div class="node-workspace-main dashboard-shell">
    <section class="bento-dashboard" aria-label="学习仪表盘">
      <p v-if="busy" class="bento-feedback" role="status">正在加载仪表盘…</p>
      <div v-else-if="loadError" class="bento-feedback" role="alert">
        {{ normalizeApiError(loadError).message }}
        <button type="button" class="wb-button wb-outlined" @click="tasks.refetch(); statusQuery.refetch(); tree.refetch(); graph.refetch()">重试</button>
      </div>
      <template v-else>
        <div class="kpi-grid">
          <section class="bento-card kpi-card">
            <h2><Layers class="size-4" />总体推进</h2>
            <p class="kpi-value">{{ totals.doneCount }} <small>/ {{ totals.effectiveTaskCount }}</small></p>
            <NodeProgressBar :progress="totals" />
          </section>
          <section class="bento-card kpi-card kpi-focus">
            <h2><CircleDot class="size-4" />进行中聚焦</h2>
            <p class="kpi-value">{{ totals.inProgressCount }}</p>
            <span class="kpi-note"><i />当前正在推进</span>
          </section>
          <section class="bento-card kpi-card kpi-review">
            <h2><Check class="size-4" />待验收 <span class="muted">Review</span></h2>
            <p class="kpi-value">{{ totals.reviewCount }}</p>
            <span class="kpi-note"><i />等待回看学习证据</span>
          </section>
          <section class="bento-card kpi-card kpi-alert" :class="{ 'has-overdue': overdue > 0 }">
            <h2><AlertTriangle class="size-4" />截止与阻塞预警</h2>
            <div class="deadline-grid">
              <div><b>{{ overdue }}</b><span>已逾期</span></div>
              <div><b>{{ dueSoon.length }}</b><span>3 天内到期</span></div>
              <div><b>{{ blocked }}</b><span>已阻塞</span></div>
            </div>
          </section>
        </div>

        <section class="bento-card section-card">
          <div class="flex flex-wrap items-center justify-between gap-3">
            <div class="flex flex-wrap items-center gap-4">
              <div class="flex items-center gap-2 text-[13px]">
                <CalendarRange class="size-4 text-[var(--accent)]" />
                <template v-if="activeCycle">
                  <strong class="font-medium text-[var(--text-primary)]">{{ activeCycle.name }}</strong>
                  <span class="font-mono text-[11px] text-[var(--text-muted)]">
                    {{ activeCycle.startDate }} ~ {{ activeCycle.endDate }}
                  </span>
                  <span class="rounded bg-[var(--surface-elevated)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]">
                    {{ activeCycle.doneTaskCount }} / {{ activeCycle.totalTaskCount }}
                  </span>
                </template>
                <span v-else class="text-[var(--text-muted)]">当前暂无活跃周期</span>
              </div>
              <div class="flex items-center gap-1.5 text-[12px] text-[var(--text-secondary)]">
                <BookOpenCheck class="size-3.5 text-[var(--text-muted)]" />
                <span>今日到期可温习：<strong class="font-mono text-[var(--text-primary)]">{{ dueReviewCount }}</strong> 项</span>
              </div>
            </div>
            <RouterLink to="/planning" class="inline-flex items-center gap-1 text-[12px] font-medium text-[var(--accent)] hover:underline">
              进入规划与复习 <ArrowUpRight class="size-3.5" />
            </RouterLink>
          </div>
        </section>

        <section class="bento-card section-card due-review-card" aria-label="今日到期温习队列">
          <header class="card-title">
            <BookOpenCheck class="size-4" />
            <h2>今日到期温习队列</h2>
            <div class="due-review-meta">
              <span v-if="reviewSummary && reviewSummary.overdueCount > 0" class="due-pill due-pill-overdue">
                已逾期 {{ reviewSummary.overdueCount }}
              </span>
              <span class="due-pill">
                今日到期 {{ reviewSummary?.dueTodayCount ?? 0 }}
              </span>
              <RouterLink to="/planning?tab=reviews" class="due-more-link">
                全部复盘 <ArrowUpRight class="size-3" />
              </RouterLink>
            </div>
          </header>

          <ul v-if="dueQueue.length" class="due-review-list">
            <li v-for="item in dueQueue.slice(0, 6)" :key="item.latestReviewId" class="due-review-row">
              <button type="button" class="due-review-target" @click="openDueTarget(item)">
                <span class="due-status-dot" :class="item.overdue ? 'is-overdue' : 'is-today'" />
                <span class="min-w-0 flex-1 truncate font-medium text-[var(--text-primary)]">
                  <code v-if="item.taskIssueKey" class="mr-1.5 font-mono text-[11px] text-[var(--text-muted)]">{{ item.taskIssueKey }}</code>
                  <span v-else-if="item.targetType === 'node'" class="mr-1 text-[11px] text-[var(--text-muted)]">[板块]</span>
                  {{ item.taskTitle ?? item.nodeName ?? '待温习项' }}
                </span>
                <span class="due-date-chip" :class="{ late: item.overdue }">
                  {{ item.overdue ? '逾期 · ' : '' }}{{ item.nextReviewDate }}
                </span>
              </button>
              <div v-if="!readOnly" class="due-quick-actions" role="group" aria-label="快速标记复习体感">
                <button
                  type="button"
                  class="due-quick-btn due-btn-solid"
                  :disabled="reviewingKeys.includes(item.latestReviewId)"
                  :title="`稳固 · 自动排期 +${item.recommendedNextDays}天`"
                  @click="quickReview(item, 'solid')"
                >
                  Solid +{{ item.recommendedNextDays }}d
                </button>
                <button
                  type="button"
                  class="due-quick-btn due-btn-fuzzy"
                  :disabled="reviewingKeys.includes(item.latestReviewId)"
                  title="模糊 · 自动排期 +3天"
                  @click="quickReview(item, 'fuzzy')"
                >
                  Fuzzy
                </button>
                <button
                  type="button"
                  class="due-quick-btn due-btn-revisit"
                  :disabled="reviewingKeys.includes(item.latestReviewId)"
                  title="需重学 · 自动排期 +1天"
                  @click="quickReview(item, 'revisit')"
                >
                  Revisit
                </button>
              </div>
            </li>
          </ul>
          <p v-else class="section-empty">
            今日暂无到期的费曼温习项，已稳固掌握的知识正在按艾宾浩斯曲线静默发酵。
          </p>
        </section>

        <section class="bento-card section-card">
          <header class="card-title"><Layers class="size-4" /><h2>学科进度</h2><span>{{ rootAreas.length }} 个顶层板块</span></header>
          <div v-if="rootAreas.length" class="subject-grid">
            <RouterLink v-for="entry in rootAreas" :key="entry.node.id" class="subject-row" :to="{ name: 'node', params: { nodeId: entry.node.id } }">
              <NodeGlyph :value="entry.node.icon" :fallback="graphColorVar(entry.progress?.defaultColorKey)" class="size-4 shrink-0" />
              <span class="min-w-0 truncate">{{ entry.node.name }}</span>
              <NodeProgressBar v-if="entry.progress" :progress="entry.progress" />
              <span v-else class="muted">—</span>
              <span class="subject-count">{{ entry.progress?.doneCount ?? 0 }} / {{ entry.progress?.effectiveTaskCount ?? 0 }}</span>
              <ArrowUpRight class="size-3.5 muted" />
            </RouterLink>
          </div>
          <p v-else class="section-empty">暂无顶层知识板块</p>
        </section>

        <div class="action-grid">
          <section class="bento-card section-card">
            <header class="card-title"><ListChecks class="size-4" /><h2>未阻塞可执行</h2><span>{{ ready.length }} 项</span></header>
            <ul v-if="ready.length">
              <li v-for="task in ready.slice(0, 7)" :key="task.id" class="action-row">
                <button type="button" class="wb-icon finish-task" :disabled="completing.includes(task.id)"
                  :aria-label="'完成任务 ' + task.title" @click="finish(task)"><Check class="size-3.5" /></button>
                <button type="button" class="action-task" @click="drawerTaskId = task.id">
                  <span class="min-w-0 truncate">{{ task.title }}</span><code>{{ task.identifier }}</code>
                </button>
              </li>
            </ul>
            <p v-else class="section-empty">当前没有可执行的未阻塞任务</p>
          </section>
          <section class="bento-card section-card">
            <header class="card-title"><Clock3 class="size-4" /><h2>进行中与近期截止</h2><span>{{ started.length }} 项进行中</span></header>
            <template v-if="focusRows.length || dueRows.length">
              <ul>
                <li v-for="{ task, date } in focusRows" :key="task.id" class="action-row">
                  <CircleDot class="size-3.5 shrink-0 text-[var(--status-blue)]" />
                  <button type="button" class="action-task" @click="drawerTaskId = task.id">
                    <span class="min-w-0 truncate">{{ task.title }}</span>
                    <time v-if="task.dueDate" :datetime="task.dueDate" :class="{ late: date.isOverdue }">{{ date.label }}</time>
                    <code v-else>{{ task.identifier }}</code>
                  </button>
                </li>
              </ul>
              <div v-if="dueRows.length" class="due-list">
                <h3>截止日期</h3>
                <ul>
                  <li v-for="{ task, date } in dueRows" :key="task.id" class="action-row">
                    <Clock3 class="size-3.5 shrink-0 muted" />
                    <button type="button" class="action-task" @click="drawerTaskId = task.id">
                      <span class="min-w-0 truncate">{{ task.title }}</span>
                      <time :datetime="task.dueDate ?? undefined" :class="{ late: date.isOverdue }">{{ date.label }}</time>
                    </button>
                  </li>
                </ul>
              </div>
            </template>
            <p v-else class="section-empty">暂无进行中任务或截止日期</p>
          </section>
        </div>

        <section class="bento-card section-card">
          <header class="card-title"><Activity class="size-4" /><h2>最近活跃板块</h2></header>
          <div v-if="recent.length" class="recent-grid">
            <RouterLink v-for="entry in recent" :key="entry.node.id" class="recent-node" :to="{ name: 'node', params: { nodeId: entry.node.id } }">
              <div class="recent-heading">
                <NodeGlyph :value="entry.node.icon" :fallback="graphColorVar(entry.progress?.defaultColorKey)" class="size-4 shrink-0" />
                <span class="truncate">{{ entry.node.name }}</span>
                <time v-if="Number.isFinite(entry.date)">{{ dateLabel.format(entry.date) }}</time>
              </div>
              <NodeProgressBar v-if="entry.progress" :progress="entry.progress" legend />
            </RouterLink>
          </div>
          <p v-else class="section-empty">暂无活跃板块</p>
        </section>
      </template>
    </section>
    <TaskDetailDrawer v-if="drawerTaskId && workspaceId" :workspace-id="workspaceId"
      :task-id="drawerTaskId" :task-order="taskOrder" :nodes="nodes" :statuses="statuses"
      @close="drawerTaskId = null" @select-task="drawerTaskId = $event" />
  </div>
</template>

<style scoped>
.dashboard-shell { height: 100%; min-height: 0; }
.bento-dashboard { flex: 1; height: 100%; min-height: 0; overflow: auto; overscroll-behavior: contain; padding: clamp(12px, 2vw, 28px); display: grid; align-content: start; gap: 14px; }
.kpi-grid, .action-grid, .subject-grid, .recent-grid { display: grid; gap: 12px; }
.kpi-grid { grid-template-columns: repeat(4, minmax(0, 1fr)); }
.action-grid, .subject-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
.recent-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.bento-card { background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: 8px; min-width: 0; }
.kpi-card { padding: 13px 14px 14px; display: grid; align-content: start; gap: 9px; }
.kpi-card h2, .card-title { display: flex; align-items: center; gap: 7px; font-size: 13px; font-weight: 600; }
.kpi-card h2 svg, .card-title svg { color: var(--text-secondary); flex-shrink: 0; }
.kpi-focus h2 svg, .kpi-focus .kpi-value { color: var(--status-blue); }
.kpi-review h2 svg, .kpi-review .kpi-value { color: var(--status-yellow); }
.kpi-value { font-size: 28px; line-height: 1.16; font-weight: 650; font-variant-numeric: tabular-nums; }
.kpi-value small { font-size: 16px; color: var(--text-muted); font-weight: 500; }
.kpi-note { display: flex; align-items: center; gap: 6px; color: var(--text-secondary); font-size: 11px; }
.kpi-note i { width: 6px; height: 6px; border-radius: 3px; background: var(--status-blue); box-shadow: 0 0 8px color-mix(in srgb, var(--status-blue) 45%, transparent); }
.kpi-review .kpi-note i { background: var(--status-yellow); box-shadow: none; }
.deadline-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 4px; }
.deadline-grid div { display: grid; gap: 4px; }
.deadline-grid b { font-size: 20px; font-variant-numeric: tabular-nums; }
.deadline-grid span, .muted, .card-title > span { color: var(--text-muted); font-size: 11px; }
.has-overdue { border-color: color-mix(in srgb, var(--wb-error) 45%, var(--border-subtle)); }
.has-overdue h2 svg, .has-overdue .deadline-grid div:first-child b { color: var(--wb-error); }
.section-card { padding: 12px 14px; }
.card-title { margin-bottom: 8px; }
.card-title > span { margin-inline-start: auto; font-weight: 400; font-variant-numeric: tabular-nums; }
.subject-grid { gap: 2px 14px; }
.subject-row { display: grid; grid-template-columns: 16px minmax(60px, 1.4fr) minmax(36px, 1fr) auto 14px; align-items: center; gap: 8px; min-height: 34px; padding-inline: 5px; border-radius: 6px; }
.subject-row:hover, .action-row:hover, .recent-node:hover { background: var(--bg-surface-hover); }
.subject-count, .action-task code, time { font-size: 11px; font-variant-numeric: tabular-nums; color: var(--text-secondary); }
.action-row { display: flex; align-items: center; gap: 6px; min-height: 33px; padding-inline: 4px; border-radius: 6px; }
.action-row > svg { margin-left: 6px; }
.action-task { display: flex; flex: 1; min-width: 0; justify-content: space-between; align-items: center; gap: 6px; padding: 6px 3px; text-align: left; }
.action-task > :last-child { flex-shrink: 0; }
.finish-task { border: 1px solid var(--border-subtle); height: 28px; width: 28px; color: var(--text-muted); }
.finish-task:hover { color: var(--status-green); background: var(--accent-soft); }
.late { color: var(--wb-error); background: color-mix(in srgb, var(--wb-error) 13%, transparent); border-radius: 4px; padding: 2px 5px; }
.due-list { border-top: 1px solid var(--border-subtle); padding-top: 6px; margin-top: 6px; }
.due-list h3 { color: var(--text-muted); font-size: 11px; margin-left: 10px; }
.recent-node { padding: 7px 6px; min-width: 0; border-radius: 6px; }
.recent-heading { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; font-weight: 550; }
.recent-heading time { margin-left: auto; flex-shrink: 0; }
.section-empty, .bento-feedback { padding: 12px 5px; color: var(--text-secondary); }
.due-review-meta { margin-inline-start: auto; display: flex; flex-wrap: wrap; align-items: center; gap: 6px; font-weight: 400; }
.due-pill { border: 1px solid var(--border-subtle); background: var(--bg-surface-subtle); color: var(--text-secondary); border-radius: 999px; padding: 1px 8px; font-size: 11px; font-variant-numeric: tabular-nums; }
.due-pill-overdue { border-color: color-mix(in srgb, var(--wb-error) 40%, transparent); background: color-mix(in srgb, var(--wb-error) 12%, transparent); color: var(--wb-error); }
.due-more-link { display: inline-flex; align-items: center; gap: 2px; font-size: 11px; color: var(--accent); margin-left: 4px; }
.due-more-link:hover { text-decoration: underline; }
.due-review-list { display: grid; gap: 6px; }
.due-review-row { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; padding: 6px 8px; border-radius: 6px; border: 1px solid var(--border-subtle); background: color-mix(in srgb, var(--bg-surface-subtle) 65%, transparent); }
.due-review-row:hover { border-color: var(--border-strong, var(--border-subtle)); background: var(--bg-surface-hover); }
.due-review-target { display: flex; flex: 1; min-width: 180px; align-items: center; gap: 8px; text-align: left; font-size: 12px; }
.due-status-dot { width: 6px; height: 6px; border-radius: 999px; flex-shrink: 0; }
.due-status-dot.is-overdue { background: var(--wb-error); }
.due-status-dot.is-today { background: var(--status-yellow); }
.due-date-chip { flex-shrink: 0; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 11px; color: var(--text-muted); }
.due-quick-actions { display: flex; align-items: center; gap: 4px; flex-shrink: 0; }
.due-quick-btn { border: 1px solid var(--border-subtle); background: var(--bg-surface); border-radius: 5px; padding: 3px 8px; font-size: 11px; font-weight: 500; font-variant-numeric: tabular-nums; transition: border-color 120ms ease, background 120ms ease, color 120ms ease; }
.due-quick-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.due-btn-solid:hover:not(:disabled) { border-color: rgba(16, 185, 129, 0.5); background: rgba(16, 185, 129, 0.12); color: #10b981; }
.due-btn-fuzzy:hover:not(:disabled) { border-color: rgba(245, 158, 11, 0.5); background: rgba(245, 158, 11, 0.12); color: #f59e0b; }
.due-btn-revisit:hover:not(:disabled) { border-color: rgba(244, 63, 94, 0.5); background: rgba(244, 63, 94, 0.12); color: #f43f5e; }
@media (max-width: 1050px) { .kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 720px) { .action-grid, .subject-grid, .recent-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
