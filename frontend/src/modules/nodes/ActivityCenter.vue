<script setup lang="ts">
import { useInfiniteQuery } from '@tanstack/vue-query'
import { Activity, Boxes, CalendarDays, ChevronDown, GitBranch, LayoutGrid, List, MessageSquareText, Zap } from 'lucide-vue-next'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { listActivities } from '@/api/activities'
import { normalizeApiError } from '@/api/client'
import { useTasksQuery, useWorkflowStatusesQuery, useWorkspaceGraphQuery } from '@/api/queries'
import type { ActivityPageResponse, KnowledgeTreeNodeResponse } from '@/api/types'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import {
  activityBody, activityLane, annotateActivities, coalesceActivities, groupTimelineByDay, isAiActivity, type ActivityLane, type TimelineEvent,
} from '@/modules/audit/auditUtils'
import { graphColorVar } from '@/modules/tasks/taskGrouping'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import ActivityEntry from './ActivityEntry.vue'
import ActivityTreeBranch, { type ActivityBranch } from './ActivityTreeBranch.vue'

const props = defineProps<{ workspaceId: string; nodes: FlatTreeOption[]; tree: KnowledgeTreeNodeResponse[] }>()
const mode = ref<'timeline' | 'board' | 'tree'>('timeline')
const source = ref<'all' | 'user' | 'ai'>('all')
const router = useRouter()
const taskPanel = useTaskPanel()
const statuses = useWorkflowStatusesQuery(() => props.workspaceId)
const tasks = useTasksQuery(() => props.workspaceId, { includeInbox: true, includeSnoozed: true })
const graph = useWorkspaceGraphQuery(() => props.workspaceId)
const taskMap = computed(() => new Map(tasks.data.value?.map((item) => [item.id, item])))
const nodeIds = computed(() => new Set(props.nodes.map((item) => item.id)))
const statusNames = computed(() => new Map(statuses.data.value?.map((item) => [item.id, item.name])))
const colors = computed(() => new Map(graph.data.value?.nodes.map((node) => [node.id, graphColorVar(node.defaultColorKey)])))

const feed = useInfiniteQuery(computed(() => {
  const workspace = props.workspaceId
  return {
    queryKey: ['workspaces', workspace, 'activities', 'center'] as const,
    enabled: Boolean(workspace),
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }: { pageParam: string | undefined }) => listActivities(workspace, { limit: 100, cursor: pageParam }),
    getNextPageParam: (page: ActivityPageResponse) => page.hasMore ? page.nextCursor ?? undefined : undefined,
    staleTime: 10_000,
  }
}))

function dayStart(offset = 0) {
  const date = new Date()
  date.setHours(0, 0, 0, 0)
  date.setDate(date.getDate() + offset)
  return date.getTime()
}

const rawEvents = computed(() => {
  const events = new Map(feed.data.value?.pages.flatMap((page) => page.items).map((item) => [item.id, item]))
  return [...events.values()]
})
const weekComplete = computed(() => Boolean(feed.data.value?.pages.length) && (!feed.hasNextPage.value
  || rawEvents.value.some((item) => Date.parse(item.createdAt) < dayStart(-6))))
watch([weekComplete, feed.hasNextPage, feed.isFetching, feed.isFetchNextPageError], ([complete, more, fetching, error]) => {
  if (!complete && more && !fetching && !error) void feed.fetchNextPage()
}, { immediate: true })

const annotated = computed(() => annotateActivities(rawEvents.value))
function matchesSource(item: TimelineEvent) {
  return source.value === 'all' || isAiActivity(item) === (source.value === 'ai')
}
const visible = computed(() => coalesceActivities(annotated.value).filter(matchesSource))
const timeline = computed(() => groupTimelineByDay(visible.value))
const recent = computed(() => annotated.value.filter((item) => matchesSource(item) && Date.parse(item.createdAt) >= dayStart(-6)))
const recentVisible = computed(() => visible.value.filter((item) => Date.parse(item.createdAt) >= dayStart(-6)))

function resolveNode(entry: TimelineEvent) {
  if (entry.entityType === 'knowledge_node') return nodeIds.value.has(entry.entityId) ? entry.entityId : undefined
  const explicitlyLogged = entry.summary?.nodeId ?? entry.summary?.sourceNodeId
  if (typeof explicitlyLogged === 'string' && nodeIds.value.has(explicitlyLogged)) return explicitlyLogged
  return entry.entityType === 'task' ? taskMap.value.get(entry.entityId)?.nodeId ?? undefined : undefined
}

const metrics = computed(() => {
  const rows = recent.value
  const comments = rows.filter((item) => activityBody(item) !== null).length
  const ai = rows.filter(isAiActivity).length
  return [
    { label: '今日动态', value: rows.filter((item) => Date.parse(item.createdAt) >= dayStart()).length, icon: CalendarDays },
    { label: '近 7 天推进任务', value: new Set(rows.filter((item) => item.statusChanged).map((item) => item.entityId)).size, icon: Zap },
    { label: '学习小结 / via MCP', value: `${comments} / ${ai}`, icon: MessageSquareText },
    { label: '近 7 天活跃板块', value: new Set(rows.map(resolveNode).filter(Boolean)).size, icon: Boxes },
  ]
})
const laneNames: { key: ActivityLane; label: string; color: string }[] = [
  { key: 'planning', label: '新建与规划', color: 'var(--accent)' },
  { key: 'progress', label: '状态推进', color: 'var(--status-blue)' },
  { key: 'reflection', label: '学习小结与 MCP 复盘', color: 'var(--status-yellow)' },
  { key: 'organize', label: '归档与整理', color: 'var(--status-gray)' },
]
const lanes = computed(() => laneNames.map((lane) => ({
  ...lane, items: recentVisible.value.filter((item) => activityLane(item) === lane.key),
})))

const branches = computed(() => {
  const byOwner = new Map<string, TimelineEvent[]>()
  for (const entry of recentVisible.value) {
    const owner = resolveNode(entry) ?? ''
    const list = byOwner.get(owner) ?? []
    list.push(entry)
    byOwner.set(owner, list)
  }
  function branchFor(node: KnowledgeTreeNodeResponse): ActivityBranch {
    const items = byOwner.get(node.id) ?? []
    const children = node.children.map(branchFor).filter((child) => child.count > 0)
    // Counts use the underlying events, including consecutive edits folded for display.
    return {
      node, items, children,
      count: items.reduce((count, item) => count + item.mergedCount, 0) + children.reduce((count, child) => count + child.count, 0),
      notes: items.filter((item) => activityBody(item) !== null).length + children.reduce((count, child) => count + child.notes, 0),
    }
  }
  return {
    roots: props.tree.map(branchFor).filter((branch) => branch.count),
    unassigned: byOwner.get('') ?? [],
  }
})
function canOpen(item: TimelineEvent) {
  return item.entityType === 'task' && taskMap.value.has(item.entityId)
    || item.entityType === 'knowledge_node' && nodeIds.value.has(item.entityId)
}
function open(item: TimelineEvent) {
  if (!canOpen(item)) return
  if (item.entityType === 'task') {
    taskPanel.value = item.entityId
  } else {
    void router.push({ name: 'node', params: { nodeId: item.entityId }, hash: '#activity-' + item.id })
  }
}
function entryColor(item: TimelineEvent) {
  return colors.value.get(resolveNode(item) ?? '')
}
function statusName(item: TimelineEvent) {
  return typeof item.summary?.statusId === 'string' ? statusNames.value.get(item.summary.statusId) : undefined
}
const taskOrder = computed(() => [...new Set((mode.value === 'timeline' ? visible.value : recentVisible.value)
  .filter((event) => event.entityType === 'task' && canOpen(event)).map((event) => event.entityId))])
</script>

<template>
  <div class="activity-center">
    <header class="center-header">
      <div class="center-heading"><Activity class="size-4" /><h1>学习动态</h1></div>
      <div class="center-controls">
        <ChoiceMenu v-model="source" label="活动来源筛选"
          :options="[{ value: 'all', label: '全部来源' }, { value: 'user', label: '人工' }, { value: 'ai', label: 'AI via MCP' }]" />
        <div class="segmented-toggle" role="group" aria-label="活动视图">
          <button type="button" :aria-pressed="mode === 'timeline'" @click="mode = 'timeline'"><List class="size-3.5" /> 时间流</button>
          <button type="button" :aria-pressed="mode === 'board'" @click="mode = 'board'"><LayoutGrid class="size-3.5" /> 动态看板</button>
          <button type="button" :aria-pressed="mode === 'tree'" @click="mode = 'tree'"><GitBranch class="size-3.5" /> 知识树归集</button>
        </div>
      </div>
    </header>
    <div class="center-scroll">
      <div class="activity-metrics" aria-label="近七天活动统计">
        <div v-for="metric in metrics" :key="metric.label" class="metric-card">
          <span><component :is="metric.icon" class="size-3.5" /> {{ metric.label }}</span>
          <strong>{{ weekComplete ? metric.value : '—' }}</strong>
        </div>
      </div>
      <p v-if="feed.isLoading.value" class="center-note" role="status">正在加载学习动态…</p>
      <div v-else-if="feed.isError.value && !feed.isFetchNextPageError.value" class="center-note" role="alert">
        {{ normalizeApiError(feed.error.value).message }} <button type="button" class="wb-button" @click="feed.refetch()">重试</button>
      </div>
      <template v-else>
        <p v-if="!weekComplete" class="center-note" role="status">
          {{ feed.isFetchNextPageError.value ? '部分动态未加载，近 7 天统计将在完整读取后显示。' : '正在读取近 7 天的动态…' }}
        </p>
        <template v-if="mode === 'timeline'">
          <p v-if="!timeline.length" class="center-note">暂无匹配的学习动态</p>
          <details v-for="group in timeline" :key="group.key" open class="timeline-day">
            <summary><ChevronDown class="size-3.5" />{{ group.label }}</summary>
            <div class="entry-grid">
              <ActivityEntry v-for="item in group.items" :key="item.id" :item="item" :nodes="nodes" :color="entryColor(item)"
                :status-name="statusName(item)" :can-open="canOpen(item)" @open="open(item)" @open-task="taskPanel = $event" />
            </div>
          </details>
        </template>
        <div v-else-if="mode === 'board'" class="activity-board" aria-label="近七天动态看板">
          <section v-for="lane in lanes" :key="lane.key" class="activity-lane">
            <h2><i :style="{ background: lane.color }" />{{ lane.label }}<span>{{ lane.items.length }}</span></h2>
            <p v-if="!lane.items.length" class="center-note">暂无动态</p>
            <div v-else class="entry-grid">
              <ActivityEntry v-for="item in lane.items" :key="item.id" :item="item" :nodes="nodes" :color="entryColor(item)"
                :status-name="statusName(item)" :can-open="canOpen(item)" compact @open="open(item)" @open-task="taskPanel = $event" />
            </div>
          </section>
        </div>
        <div v-else class="entry-grid" aria-label="近七天知识树动态归集">
          <p v-if="!branches.roots.length && !branches.unassigned.length" class="center-note">暂无匹配的近 7 天动态</p>
          <ActivityTreeBranch v-for="branch in branches.roots" :key="branch.node.id" :branch="branch" :nodes="nodes"
            :colors="colors" :statuses="statusNames" :can-open="canOpen" @open="open" @open-task="taskPanel = $event" />
          <details v-if="branches.unassigned.length" class="unassigned-branch">
            <summary>收件箱与空间动态 · {{ branches.unassigned.length }} 条</summary>
            <ActivityEntry v-for="item in branches.unassigned" :key="item.id" :item="item" :nodes="nodes"
              :status-name="statusName(item)" :can-open="canOpen(item)" @open="open(item)" @open-task="taskPanel = $event" />
          </details>
        </div>
        <button v-if="feed.hasNextPage.value && (mode === 'timeline' || feed.isFetchNextPageError.value)" type="button"
          class="wb-button wb-outlined more-events" :disabled="feed.isFetching.value" @click="feed.fetchNextPage()">
          {{ feed.isFetchNextPageError.value ? '重试加载' : feed.isFetchingNextPage.value ? '加载中…' : '加载更早动态' }}
        </button>
      </template>
    </div>
    <TaskDetailDrawer v-if="taskPanel && workspaceId" :workspace-id="workspaceId" :task-id="taskPanel"
      :task-order="taskOrder" :nodes="nodes" :statuses="statuses.data.value ?? []"
      @close="taskPanel = null" @select-task="taskPanel = $event" />
  </div>
</template>

<style scoped>
.activity-center { height: 100%; min-height: 0; display: flex; flex-direction: column; }
.center-header { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; padding: 8px 14px; border-bottom: 1px solid var(--border-subtle); }
.center-heading, .center-controls { display: flex; align-items: center; gap: 7px; }
.center-heading { color: var(--text-primary); font-weight: 600; }
.center-heading svg { color: var(--accent); }
.center-controls { flex-wrap: wrap; }
.center-controls .segmented-toggle button { display: inline-flex; align-items: center; gap: 4px; }
.center-scroll { flex: 1; min-height: 0; overflow: auto; padding: clamp(10px, 2vw, 22px); }
.activity-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-bottom: 16px; }
.metric-card { display: grid; gap: 5px; padding: 9px 12px; background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: 8px; }
.metric-card > span { display: flex; align-items: center; gap: 6px; color: var(--text-secondary); font-size: 12px; }
.metric-card svg { color: var(--accent); }
.metric-card strong { font-size: 20px; font-variant-numeric: tabular-nums; }
.timeline-day { margin: 0 0 10px; }
.timeline-day > summary { display: flex; align-items: center; gap: 5px; color: var(--text-secondary); font-weight: 550; cursor: pointer; min-height: 28px; }
.timeline-day:not([open]) > summary svg { transform: rotate(-90deg); }
.entry-grid { display: grid; gap: 5px; }
.activity-board { display: grid; grid-template-columns: repeat(4, minmax(184px, 1fr)); gap: 9px; overflow-x: auto; }
.activity-lane { padding: 7px; border-radius: 8px; background: var(--bg-surface-subtle); }
.activity-lane h2 { display: flex; align-items: center; gap: 6px; padding: 4px 2px 8px; font-size: 12px; font-weight: 600; }
.activity-lane h2 i { width: 6px; height: 6px; border-radius: 2px; flex-shrink: 0; }
.activity-lane h2 span { color: var(--text-muted); margin-left: auto; font-variant-numeric: tabular-nums; }
.unassigned-branch { padding: 7px 9px; border: 1px solid var(--border-subtle); border-radius: 8px; }
.unassigned-branch summary { cursor: pointer; padding-block: 3px; }
.center-note { padding: 8px 3px; font-size: 12px; color: var(--text-secondary); }
.more-events { margin-top: 10px; }
@media (max-width: 880px) { .activity-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
