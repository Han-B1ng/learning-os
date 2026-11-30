<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Layers, ListTodo, RotateCcw, SlidersHorizontal, Trash2 } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { listActivities } from '@/api/activities'
import { normalizeApiError } from '@/api/client'
import {
  useActivitiesQuery,
  useKnowledgeTreeQuery,
  usePermanentlyDeleteNodeMutation,
  usePermanentlyDeleteTaskMutation,
  useRestoreNodeMutation,
  useRestoreTaskMutation,
  useTrashQuery,
} from '@/api/queries'
import type { ActivityLogResponse, TrashedNodeItem, TrashedTaskItem, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import {
  formatActivityAction,
  formatActivityTime,
  getNodeRestorePlan,
  getTaskRestorePlan,
  groupActivitiesByDate,
  isAiActivity,
} from '@/modules/audit/auditUtils'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()

const workspaceId = computed(() => store.activeWorkspaceId ?? '')
const activeTab = computed<'activity' | 'trash'>(() => (route.name === 'trash' ? 'trash' : 'activity'))

// Queries
const activitiesQuery = useActivitiesQuery(workspaceId, { limit: 30 })
const trashQuery = useTrashQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)

const restoreNode = useRestoreNodeMutation()
const restoreTask = useRestoreTaskMutation()
const deleteNode = usePermanentlyDeleteNodeMutation()
const deleteTask = usePermanentlyDeleteTaskMutation()

const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))

// Activity pagination + source filter
const sourceFilter = ref<'all' | 'user' | 'ai'>('all')
const extraActivities = ref<ActivityLogResponse[]>([])
const nextCursor = ref<string | null>(null)
const hasMore = ref(false)
const loadingMore = ref(false)

watch(
  () => activitiesQuery.data.value,
  (page) => {
    extraActivities.value = []
    nextCursor.value = page?.nextCursor ?? null
    hasMore.value = Boolean(page?.hasMore && page?.nextCursor)
  },
  { immediate: true },
)

const allActivities = computed(() => {
  const first = activitiesQuery.data.value?.items ?? []
  const seen = new Set(first.map((i) => i.id))
  const merged = [...first]
  for (const item of extraActivities.value) {
    if (!seen.has(item.id)) {
      seen.add(item.id)
      merged.push(item)
    }
  }
  return merged.filter((item) => {
    if (sourceFilter.value === 'all') return true
    const ai = isAiActivity(item)
    return sourceFilter.value === 'ai' ? ai : !ai
  })
})

const groupedActivities = computed(() => groupActivitiesByDate(allActivities.value))

async function loadMoreActivities() {
  if (!workspaceId.value || !nextCursor.value || loadingMore.value) return
  loadingMore.value = true
  try {
    const page = await listActivities(workspaceId.value, { limit: 30, cursor: nextCursor.value })
    extraActivities.value = [...extraActivities.value, ...page.items]
    nextCursor.value = page.nextCursor
    hasMore.value = Boolean(page.hasMore && page.nextCursor)
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    loadingMore.value = false
  }
}

// Trash filtering & modals
const trashFilter = ref<'all' | 'node' | 'task'>('all')

type TrashEntry =
  | { kind: 'node'; id: UUID; deletedAt: string; item: TrashedNodeItem; plan: ReturnType<typeof getNodeRestorePlan> }
  | { kind: 'task'; id: UUID; deletedAt: string; item: TrashedTaskItem; plan: ReturnType<typeof getTaskRestorePlan> }

const trashEntries = computed<TrashEntry[]>(() => {
  const data = trashQuery.data.value
  if (!data) return []
  const nodes: TrashEntry[] = data.trashedNodes.map((item) => ({
    kind: 'node',
    id: item.id,
    deletedAt: item.deletedAt,
    item,
    plan: getNodeRestorePlan(item),
  }))
  const tasks: TrashEntry[] = data.trashedTasks.map((item) => ({
    kind: 'task',
    id: item.id,
    deletedAt: item.deletedAt,
    item,
    plan: getTaskRestorePlan(item),
  }))
  return [...nodes, ...tasks]
    .filter((entry) => trashFilter.value === 'all' || entry.kind === trashFilter.value)
    .sort((a, b) => Date.parse(b.deletedAt) - Date.parse(a.deletedAt))
})

const restoreModalEntry = ref<TrashEntry | null>(null)
const reparentTargetId = ref<string>('')
const reparentMoveToRoot = ref(false)
const restoreError = ref('')

const deleteModalEntry = ref<TrashEntry | null>(null)
const deleteError = ref('')

const trashBusy = computed(
  () =>
    restoreNode.isPending.value ||
    restoreTask.isPending.value ||
    deleteNode.isPending.value ||
    deleteTask.isPending.value,
)

function openRestoreModal(entry: TrashEntry) {
  restoreModalEntry.value = entry
  reparentTargetId.value = flatNodes.value[0]?.id ?? ''
  reparentMoveToRoot.value = entry.kind === 'node' && entry.plan.needsReparent && flatNodes.value.length === 0
  restoreError.value = ''
}

async function submitRestore() {
  const entry = restoreModalEntry.value
  if (!entry || !workspaceId.value || trashBusy.value) return
  restoreError.value = ''
  try {
    if (entry.kind === 'node') {
      if (entry.plan.needsReparent) {
        if (!reparentMoveToRoot.value && !reparentTargetId.value) {
          restoreError.value = '请选择目标父板块或勾选移至空间顶层。'
          return
        }
        await restoreNode.mutateAsync({
          workspaceId: workspaceId.value,
          args: [
            entry.id,
            reparentMoveToRoot.value
              ? { moveToRoot: true, version: entry.item.version }
              : { parentId: reparentTargetId.value, version: entry.item.version },
          ],
        })
      } else {
        await restoreNode.mutateAsync({
          workspaceId: workspaceId.value,
          args: [entry.id, { version: entry.item.version }],
        })
      }
      store.pushToast(`已恢复知识子树「${entry.item.name}」`, 'success')
    } else {
      if (entry.plan.needsReparent) {
        if (!reparentTargetId.value) {
          restoreError.value = '请选择一个活跃的目标板块。'
          return
        }
        await restoreTask.mutateAsync({
          workspaceId: workspaceId.value,
          args: [entry.id, { targetNodeId: reparentTargetId.value, version: entry.item.version }],
        })
      } else {
        await restoreTask.mutateAsync({
          workspaceId: workspaceId.value,
          args: [entry.id, { version: entry.item.version }],
        })
      }
      store.pushToast(`已恢复任务「${entry.item.title}」`, 'success')
    }
    restoreModalEntry.value = null
  } catch (err) {
    restoreError.value = normalizeApiError(err).message
  }
}

async function submitPermanentDelete() {
  const entry = deleteModalEntry.value
  if (!entry || !workspaceId.value || trashBusy.value) return
  deleteError.value = ''
  try {
    if (entry.kind === 'node') {
      await deleteNode.mutateAsync({ workspaceId: workspaceId.value, args: [entry.id] })
      store.pushToast(`已永久删除板块「${entry.item.name}」`, 'success')
    } else {
      await deleteTask.mutateAsync({ workspaceId: workspaceId.value, args: [entry.id] })
      store.pushToast(`已永久删除任务「${entry.item.title}」`, 'success')
    }
    deleteModalEntry.value = null
  } catch (err) {
    deleteError.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <section class="node-workspace-main h-full">
    <!-- Top Tabs Bar (L_Activity.png & L2_Trash.png) -->
    <header class="audit-header">
      <nav class="node-tabs mt-0!" aria-label="活动与回收站切换">
        <button
          type="button"
          class="node-tab"
          :class="{ 'is-active': activeTab === 'activity' }"
          :aria-current="activeTab === 'activity' ? 'page' : undefined"
          @click="router.push({ name: 'activity' })"
        >
          活动
        </button>
        <button
          type="button"
          class="node-tab"
          :class="{ 'is-active': activeTab === 'trash' }"
          :aria-current="activeTab === 'trash' ? 'page' : undefined"
          @click="router.push({ name: 'trash' })"
        >
          回收站
        </button>
      </nav>

      <div class="ml-auto flex items-center gap-2 pb-1.5">
        <label v-if="activeTab === 'activity'" class="wb-button cursor-pointer gap-1.5" aria-label="按来源筛选">
          <SlidersHorizontal class="size-3.5" />
          <select v-model="sourceFilter" class="toolbar-inline-select" aria-label="活动来源筛选">
            <option value="all">全部来源</option>
            <option value="user">用户操作</option>
            <option value="ai">AI (MCP)</option>
          </select>
        </label>

        <label v-else class="wb-button cursor-pointer gap-1.5" aria-label="按回收站类型筛选">
          <SlidersHorizontal class="size-3.5" />
          <select v-model="trashFilter" class="toolbar-inline-select" aria-label="回收站类型筛选">
            <option value="all">全部类型</option>
            <option value="node">知识子树</option>
            <option value="task">任务</option>
          </select>
        </label>
      </div>
    </header>

    <!-- Activity Timeline Tab (L_Activity.png) -->
    <div v-if="activeTab === 'activity'" class="min-h-0 flex-1 overflow-auto px-6 py-5">
      <p v-if="activitiesQuery.isLoading.value" role="status" class="text-xs text-[var(--text-muted)]">
        正在加载活动记录…
      </p>
      <div v-else-if="activitiesQuery.isError.value" role="alert" class="flex items-center gap-2">
        <span class="wb-error text-xs">{{ normalizeApiError(activitiesQuery.error.value).message }}</span>
        <button type="button" class="wb-button" @click="activitiesQuery.refetch()">重试</button>
      </div>
      <p v-else-if="!groupedActivities.length" class="py-10 text-center text-xs text-[var(--text-muted)]">
        暂无匹配的活动记录
      </p>
      <div v-else class="grid gap-6">
        <section v-for="group in groupedActivities" :key="group.key">
          <h2 class="mb-2 text-sm font-semibold text-[var(--text-primary)]">{{ group.label }}</h2>
          <ol class="activity-timeline">
            <li v-for="item in group.items" :key="item.id" class="activity-row">
              <span class="activity-dot" aria-hidden="true" />
              <time class="w-11 shrink-0 font-mono text-xs tabular-nums text-[var(--text-muted)]" :datetime="item.createdAt">
                {{ formatActivityTime(item.createdAt) }}
              </time>
              <span class="activity-source-badge" :class="{ 'is-ai': isAiActivity(item) }">
                {{ formatActivityAction(item).sourceLabel }}
              </span>
              <span class="w-28 shrink-0 truncate text-xs text-[var(--text-secondary)]">
                {{ formatActivityAction(item).actorLabel }}
              </span>
              <span class="w-36 shrink-0 truncate text-xs text-[var(--text-secondary)]">
                {{ formatActivityAction(item).verb }}
              </span>
              <span class="min-w-0 flex-1 truncate text-xs font-medium text-[var(--text-primary)]">
                {{ formatActivityAction(item).target }}
              </span>
            </li>
          </ol>
        </section>

        <div v-if="hasMore" class="pt-2">
          <button type="button" class="wb-button wb-outlined" :disabled="loadingMore" @click="loadMoreActivities">
            {{ loadingMore ? '加载中…' : '加载更多活动' }}
          </button>
        </div>
      </div>
    </div>

    <!-- Trash Tab (L2_Trash.png) -->
    <div v-else class="min-h-0 flex-1 overflow-auto px-6 py-5">
      <div class="mb-3 flex items-baseline gap-3 border-b border-[var(--border-subtle)] pb-2.5">
        <h2 class="text-sm font-semibold text-[var(--text-primary)]">待恢复</h2>
        <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ trashEntries.length }} 项</span>
      </div>

      <p v-if="trashQuery.isLoading.value" role="status" class="text-xs text-[var(--text-muted)]">
        正在加载回收站…
      </p>
      <div v-else-if="trashQuery.isError.value" role="alert" class="flex items-center gap-2">
        <span class="wb-error text-xs">{{ normalizeApiError(trashQuery.error.value).message }}</span>
        <button type="button" class="wb-button" @click="trashQuery.refetch()">重试</button>
      </div>
      <p v-else-if="!trashEntries.length" class="py-10 text-center text-xs text-[var(--text-muted)]">
        回收站为空
      </p>
      <ul v-else class="grid">
        <li v-for="entry in trashEntries" :key="`${entry.kind}-${entry.id}`" class="trash-row">
          <component
            :is="entry.kind === 'node' ? Layers : ListTodo"
            class="size-4 shrink-0 text-[var(--text-muted)]"
          />
          <div class="min-w-0 flex-1">
            <div class="truncate text-[13px] font-medium text-[var(--text-primary)]">
              {{ entry.kind === 'node' ? entry.item.name : entry.item.title }}
            </div>
            <div class="mt-0.5 truncate text-xs text-[var(--text-muted)]">
              <template v-if="entry.kind === 'node'">
                知识子树
              </template>
              <template v-else>
                任务 · <span class="font-mono tabular-nums">{{ entry.item.taskKey }}</span>
                <template v-if="entry.item.primaryNodeName"> · {{ entry.item.primaryNodeName }}</template>
              </template>
            </div>
          </div>

          <span
            class="shrink-0 text-xs"
            :class="entry.plan.needsReparent ? 'text-[var(--status-yellow)]' : 'text-[var(--text-muted)]'"
          >
            {{ entry.plan.statusLabel }}
          </span>

          <div class="flex shrink-0 items-center gap-2">
            <button type="button" class="wb-button wb-outlined" :disabled="trashBusy" @click="openRestoreModal(entry)">
              <RotateCcw class="size-3.5" /> 恢复
            </button>
            <button
              type="button"
              class="wb-button wb-error"
              :disabled="trashBusy"
              @click="deleteModalEntry = entry; deleteError = ''"
            >
              <Trash2 class="size-3.5" /> 永久删除
            </button>
          </div>
        </li>
      </ul>
    </div>

    <!-- Restore Modal (Direct or Reparent) -->
    <BaseModal
      :open="Boolean(restoreModalEntry)"
      :busy="trashBusy"
      :title="restoreModalEntry?.plan.needsReparent ? '恢复并重选归属板块' : '确认恢复'"
      @close="restoreModalEntry = null"
    >
      <form v-if="restoreModalEntry" class="grid gap-3 text-xs" @submit.prevent="submitRestore">
        <p v-if="!restoreModalEntry.plan.needsReparent" class="text-[var(--text-secondary)]">
          确认将「<strong class="text-[var(--text-primary)]">{{ restoreModalEntry.kind === 'node' ? restoreModalEntry.item.name : restoreModalEntry.item.title }}</strong>」恢复到原位置？
        </p>

        <template v-else>
          <p class="text-[var(--status-yellow)]">
            原父板块当前也在回收站中，请重新选择一个活跃的归属板块{{ restoreModalEntry.kind === 'node' ? '，或移至空间顶层' : '' }}。
          </p>

          <label v-if="restoreModalEntry.kind === 'node'" class="filter-check">
            <input v-model="reparentMoveToRoot" type="checkbox" />
            <span class="text-[var(--text-primary)]">移至空间顶层（根节点）</span>
          </label>

          <select
            v-if="!reparentMoveToRoot"
            v-model="reparentTargetId"
            class="wb-field w-full"
            aria-label="选择恢复目标板块"
            required
          >
            <option value="">{{ flatNodes.length ? '选择活跃板块…' : '当前空间暂无活跃板块' }}</option>
            <option v-for="row in flatNodes" :key="row.id" :value="row.id">{{ row.pathLabel }}</option>
          </select>
        </template>

        <p v-if="restoreError" class="wb-error" role="alert">{{ restoreError }}</p>

        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" :disabled="trashBusy" @click="restoreModalEntry = null">取消</button>
          <button type="submit" class="wb-button wb-primary" :disabled="trashBusy">确认恢复</button>
        </div>
      </form>
    </BaseModal>

    <!-- Permanent Delete Confirmation Modal -->
    <BaseModal
      :open="Boolean(deleteModalEntry)"
      :busy="trashBusy"
      title="确认永久删除"
      @close="deleteModalEntry = null"
    >
      <div v-if="deleteModalEntry" class="grid gap-3 text-xs">
        <p class="text-[var(--text-secondary)]">
          永久删除「<strong class="text-[var(--text-primary)]">{{ deleteModalEntry.kind === 'node' ? deleteModalEntry.item.name : deleteModalEntry.item.title }}</strong>」后将无法找回{{ deleteModalEntry.kind === 'node' ? '（包含其下属子树）' : '' }}。
        </p>
        <p v-if="deleteError" class="wb-error" role="alert">{{ deleteError }}</p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" :disabled="trashBusy" @click="deleteModalEntry = null">取消</button>
          <button type="button" class="wb-button wb-primary" :disabled="trashBusy" @click="submitPermanentDelete">
            永久删除
          </button>
        </div>
      </div>
    </BaseModal>
  </section>
</template>
