<script setup lang="ts">
import { computed } from 'vue'
import { Box, ChevronRight, CircleDot, Clock, ListChecks } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import {
  useKnowledgeTreeQuery,
  useTasksQuery,
  useWorkflowStatusesQuery,
  useWorkspaceGraphQuery,
} from '@/api/queries'
import type { UUID } from '@/api/types'
import { useTaskPanel } from '@/modules/tasks/useTaskPanel'
import TaskDetailDrawer from '@/modules/tasks/TaskDetailDrawer.vue'
import {
  formatDueDate,
  graphColorVar,
  isTaskUnblocked,
  PRIORITY_META,
  PRIORITY_ORDER,
} from '@/modules/tasks/taskGrouping'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const router = useRouter()
const store = useWorkbenchStore()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')

const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const statusesQuery = useWorkflowStatusesQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const graphQuery = useWorkspaceGraphQuery(workspaceId)

const statuses = computed(() => statusesQuery.data.value ?? [])
const statusMap = computed(() => new Map(statuses.value.map((s) => [s.id, s])))
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const graphNodeMap = computed(() => new Map((graphQuery.data.value?.nodes ?? []).map((n) => [n.id, n])))

const drawerTaskId = useTaskPanel()

const activeTopLevelTasks = computed(() =>
  (tasksQuery.data.value ?? []).filter((t) => !t.parentTaskId && !t.archivedAt),
)

// 1. 进行中任务
const inProgressTasks = computed(() =>
  activeTopLevelTasks.value
    .filter((t) => statusMap.value.get(t.statusId)?.category === 'in_progress')
    .slice(0, 6),
)

// 2. 近期截止（按 dueDate 升序，排除已完成与取消）
const upcomingDueTasks = computed(() =>
  activeTopLevelTasks.value
    .filter((t) => {
      if (!t.dueDate) return false
      const cat = statusMap.value.get(t.statusId)?.category
      return cat !== 'done' && cat !== 'canceled'
    })
    .sort((a, b) => (a.dueDate ?? '').localeCompare(b.dueDate ?? ''))
    .slice(0, 6),
)

// 3. 未阻塞可执行（活跃待办/进行中且无未完成先修阻塞）
const readyTasks = computed(() =>
  activeTopLevelTasks.value
    .filter((t) => {
      const cat = statusMap.value.get(t.statusId)?.category
      return (cat === 'todo' || cat === 'in_progress') && isTaskUnblocked(t)
    })
    .sort((a, b) => PRIORITY_ORDER.indexOf(a.priority) - PRIORITY_ORDER.indexOf(b.priority))
    .slice(0, 6),
)

// 4. 最近活跃板块（3列卡片）
const recentNodes = computed(() => {
  const latestByNode = new Map<UUID, { updatedAt: number; count: number }>()
  for (const task of activeTopLevelTasks.value) {
    if (!task.nodeId) continue
    const ts = Date.parse(task.updatedAt)
    const prev = latestByNode.get(task.nodeId)
    if (!prev) {
      latestByNode.set(task.nodeId, { updatedAt: ts, count: 1 })
    } else {
      prev.count++
      if (ts > prev.updatedAt) prev.updatedAt = ts
    }
  }

  return [...flatNodes.value]
    .sort((a, b) => {
      const ta = latestByNode.get(a.id)?.updatedAt ?? Date.parse(a.node.updatedAt)
      const tb = latestByNode.get(b.id)?.updatedAt ?? Date.parse(b.node.updatedAt)
      return tb - ta
    })
    .slice(0, 3)
    .map((row) => {
      const g = graphNodeMap.value.get(row.id)
      const info = latestByNode.get(row.id)
      const summary = g?.reviewCount
        ? `${g.reviewCount} 项待验收`
        : g?.inProgressCount
          ? `${g.inProgressCount} 项进行中`
          : info
            ? `${info.count} 项活跃任务`
            : '暂无活跃任务'
      return {
        id: row.id,
        name: row.name,
        colorVar: graphColorVar(g?.defaultColorKey),
        summary,
        dateLabel: formatNodeDate(info?.updatedAt ?? Date.parse(row.node.updatedAt)),
      }
    })
})

function formatNodeDate(ts: number): string {
  if (!Number.isFinite(ts)) return ''
  const d = new Date(ts)
  const now = new Date()
  if (d.toDateString() === now.toDateString()) return '今天'
  now.setDate(now.getDate() - 1)
  if (d.toDateString() === now.toDateString()) return '昨天'
  return `${d.getMonth() + 1}月${d.getDate()}日`
}
</script>

<template>
  <div class="node-workspace">
    <div class="node-workspace-main">
      <div class="dashboard-scroll">
        <div class="dashboard-top-grid">
          <!-- Left column: 进行中任务 + 未阻塞可执行 -->
          <div class="grid gap-8 content-start">
            <section class="dashboard-section">
              <div class="dashboard-section-head">
                <h2>进行中任务</h2>
                <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ inProgressTasks.length }}</span>
              </div>
              <div v-if="inProgressTasks.length" class="dashboard-list">
                <button
                  v-for="task in inProgressTasks"
                  :key="task.id"
                  type="button"
                  class="dashboard-row"
                  :class="{ 'is-selected': drawerTaskId === task.id }"
                  @click="drawerTaskId = task.id"
                >
                  <CircleDot class="size-3.5 shrink-0 text-[var(--status-blue)]" />
                  <span class="min-w-0 flex-1 truncate text-left text-[var(--text-primary)]">{{ task.title }}</span>
                  <span v-if="task.isBlocked" class="blocked-pill shrink-0">
                    <span class="blocked-dot" /> Blocked
                  </span>
                  <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ task.identifier }}</span>
                  <ChevronRight class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                </button>
              </div>
              <p v-else class="py-4 text-xs text-[var(--text-muted)]">当前没有进行中的任务</p>
            </section>

            <section class="dashboard-section">
              <div class="dashboard-section-head">
                <h2>未阻塞可执行</h2>
                <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ readyTasks.length }}</span>
              </div>
              <div v-if="readyTasks.length" class="dashboard-list">
                <button
                  v-for="task in readyTasks"
                  :key="task.id"
                  type="button"
                  class="dashboard-row"
                  :class="{ 'is-selected': drawerTaskId === task.id }"
                  @click="drawerTaskId = task.id"
                >
                  <ListChecks class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                  <span class="min-w-0 flex-1 truncate text-left text-[var(--text-primary)]">{{ task.title }}</span>
                  <span class="text-xs" :style="{ color: PRIORITY_META[task.priority].colorVar }">
                    {{ PRIORITY_META[task.priority].shortLabel }}
                  </span>
                  <span class="text-[var(--text-muted)]">·</span>
                  <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ task.identifier }}</span>
                  <ChevronRight class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                </button>
              </div>
              <p v-else class="py-4 text-xs text-[var(--text-muted)]">暂无未阻塞的可执行任务</p>
            </section>
          </div>

          <!-- Right column: 近期截止 -->
          <section class="dashboard-section content-start">
            <div class="dashboard-section-head">
              <h2>近期截止</h2>
              <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ upcomingDueTasks.length }}</span>
            </div>
            <div v-if="upcomingDueTasks.length" class="dashboard-list">
              <button
                v-for="task in upcomingDueTasks"
                :key="task.id"
                type="button"
                class="dashboard-row"
                :class="{ 'is-selected': drawerTaskId === task.id }"
                @click="drawerTaskId = task.id"
              >
                <Clock class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                <span class="min-w-0 flex-1 truncate text-left text-[var(--text-primary)]">{{ task.title }}</span>
                <span
                  class="text-xs tabular-nums"
                  :class="formatDueDate(task.dueDate).isOverdue ? 'wb-error' : 'text-[var(--text-muted)]'"
                >
                  {{ formatDueDate(task.dueDate).label }}
                </span>
                <ChevronRight class="size-3.5 shrink-0 text-[var(--text-muted)]" />
              </button>
            </div>
            <p v-else class="py-4 text-xs text-[var(--text-muted)]">暂无设置截止日期的活跃任务</p>
          </section>
        </div>

        <!-- Bottom: 最近活跃板块 (3 columns) -->
        <section class="mt-10">
          <div class="dashboard-section-head mb-3">
            <h2>最近活跃板块</h2>
          </div>
          <div v-if="recentNodes.length" class="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <button
              v-for="item in recentNodes"
              :key="item.id"
              type="button"
              class="recent-node-card"
              @click="router.push({ name: 'node', params: { nodeId: item.id } })"
            >
              <div class="flex items-center gap-2">
                <Box class="size-4 shrink-0" :style="{ color: item.colorVar }" />
                <span class="truncate font-medium text-[var(--text-primary)]">{{ item.name }}</span>
              </div>
              <p class="mt-1.5 text-xs text-[var(--text-muted)]">
                {{ item.dateLabel }} · {{ item.summary }}
              </p>
            </button>
          </div>
          <p v-else class="text-xs text-[var(--text-muted)]">当前空间暂无知识板块</p>
        </section>
      </div>
    </div>

    <TaskDetailDrawer
      v-if="drawerTaskId && workspaceId"
      :workspace-id="workspaceId"
      :task-id="drawerTaskId" :task-order="Array.from(new Set([...inProgressTasks, ...upcomingDueTasks, ...readyTasks].map((task) => task.id)))"
      :statuses="statuses"
      :nodes="flatNodes"
      @close="drawerTaskId = null"
      @select-task="(id) => { drawerTaskId = id }"
    />
  </div>
</template>
