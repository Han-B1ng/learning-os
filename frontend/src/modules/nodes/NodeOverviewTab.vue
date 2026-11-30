<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  ArrowUpRight,
  BookOpen,
  FileText,
  Globe,
  Link2,
  ListTodo,
  Network,
  Pencil,
  Plus,
  X,
} from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useBacklinksQuery,
  useCreateLinkMutation,
  useCreateResourceMutation,
  useDeleteLinkMutation,
  useDeleteResourceMutation,
  useLocalGraphQuery,
  useNodeLinksQuery,
  useResourcesQuery,
  useUpdateNodeMutation,
} from '@/api/queries'
import type {
  GraphNodeResponse,
  KnowledgeTreeNodeResponse,
  UUID,
  WorkspaceResponse,
} from '@/api/types'
import { graphColorVar } from '@/modules/tasks/taskGrouping'
import WikilinkText from '@/modules/tasks/WikilinkText.vue'
import WikilinkTextarea from '@/modules/tasks/WikilinkTextarea.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaceId: UUID
  workspace: WorkspaceResponse | null
  node: KnowledgeTreeNodeResponse
  graphNode: GraphNodeResponse | null
  graphNodesMap: ReadonlyMap<UUID, GraphNodeResponse>
  flatNodes: FlatTreeOption[]
  nodePath: string
}>()

const emit = defineEmits<{
  switchToTasks: []
  openTask: [taskId: UUID]
}>()

const router = useRouter()
const store = useWorkbenchStore()

const nodeId = computed(() => props.node.id)
const depth = ref<1 | 2>(1)

const nodeLinksQuery = useNodeLinksQuery(() => props.workspaceId, nodeId)
const resourcesQuery = useResourcesQuery(() => props.workspaceId, () => ({ nodeId: props.node.id }))
const backlinksQuery = useBacklinksQuery(() => props.workspaceId, nodeId)
const localGraphQuery = useLocalGraphQuery(() => props.workspaceId, nodeId, () => ({ depth: depth.value }))

const updateNode = useUpdateNodeMutation()
const createLink = useCreateLinkMutation()
const deleteLink = useDeleteLinkMutation()
const createResource = useCreateResourceMutation()
const deleteResource = useDeleteResourceMutation()

// Description editing
const editingDesc = ref(false)
const descDraft = ref('')

// Internal node link adding
const linkPickerOpen = ref(false)
const linkTargetId = ref('')

// Resource adding
const resourceOpen = ref(false)
const resTitle = ref('')
const resUrl = ref('')
const resType = ref<'link' | 'note'>('link')

watch(
  () => props.node.id,
  () => {
    editingDesc.value = false
    descDraft.value = props.node.description ?? ''
    linkPickerOpen.value = false
    linkTargetId.value = ''
    resourceOpen.value = false
  },
  { immediate: true },
)

watch(
  () => props.node.description,
  (val) => {
    if (!editingDesc.value) descDraft.value = val ?? ''
  },
)

const childCards = computed(() =>
  (props.node.children ?? []).map((child) => {
    const stat = props.graphNodesMap.get(child.id)
    const total = stat ? stat.effectiveTaskCount + stat.backlogCount : 0
    return {
      node: child,
      colorVar: graphColorVar(stat?.defaultColorKey),
      taskCount: total,
    }
  }),
)

const resolvedLinks = computed(() => {
  const list = nodeLinksQuery.data.value ?? []
  const byId = new Map(props.flatNodes.map((n) => [n.id, n]))
  return list
    .map((link) => {
      const otherId = link.sourceNodeId === props.node.id ? link.targetNodeId : link.sourceNodeId
      const other = byId.get(otherId)
      return other ? { linkId: link.id, nodeId: other.id, name: other.name, pathLabel: other.pathLabel } : null
    })
    .filter((item): item is NonNullable<typeof item> => Boolean(item))
})

const availableNodesForLink = computed(() => {
  const existing = new Set(resolvedLinks.value.map((l) => l.nodeId))
  existing.add(props.node.id)
  return props.flatNodes.filter((row) => !existing.has(row.id))
})

const resources = computed(() => resourcesQuery.data.value ?? [])
const backlinks = computed(() => backlinksQuery.data.value ?? null)

const backlinkTasks = computed(() => {
  if (!backlinks.value) return []
  const seen = new Set<UUID>()
  const merged = [...backlinks.value.mentionedByTasks, ...backlinks.value.linkedTasks]
  return merged.filter((item) => {
    if (seen.has(item.id)) return false
    seen.add(item.id)
    return true
  })
})

const backlinkNodes = computed(() => {
  if (!backlinks.value) return []
  const seen = new Set<UUID>()
  const merged = [...backlinks.value.mentionedByNodes, ...backlinks.value.linkedNodes]
  return merged.filter((item) => {
    if (item.id === props.node.id || seen.has(item.id)) return false
    seen.add(item.id)
    return true
  })
})

// Progress stats
const progressStats = computed(() => {
  const g = props.graphNode
  const done = g?.doneCount ?? 0
  const effective = g?.effectiveTaskCount ?? 0
  const inProgress = g?.inProgressCount ?? 0
  const review = g?.reviewCount ?? 0
  const todo = g?.todoCount ?? 0
  const backlog = g?.backlogCount ?? 0
  const totalForBar = inProgress + review + todo + backlog + done
  const pct = (n: number) => (totalForBar > 0 ? `${(n / totalForBar) * 100}%` : '0%')
  return {
    done,
    effective,
    inProgress,
    review,
    todo,
    backlog,
    totalForBar,
    segments: [
      { key: 'done', width: pct(done), color: 'var(--status-green)' },
      { key: 'in_progress', width: pct(inProgress), color: 'var(--status-blue)' },
      { key: 'review', width: pct(review), color: 'var(--status-yellow)' },
      { key: 'todo', width: pct(todo), color: 'var(--status-gray)' },
      { key: 'backlog', width: pct(backlog), color: 'var(--border-strong)' },
    ],
  }
})

// Lightweight local graph SVG preview (F3 will plug in G6 canvas)
const localGraphPreview = computed(() => {
  const data = localGraphQuery.data.value
  if (!data || !data.nodes.length) return { center: null, neighbors: [] as { id: UUID; name: string; color: string; x: number; y: number; dashed: boolean }[] }
  const center = data.nodes.find((n) => n.id === data.centerNodeId) ?? data.nodes[0]
  const others = data.nodes.filter((n) => n.id !== center.id).slice(0, 6)
  const linkPairSet = new Set(
    data.links.flatMap((l) => [`${l.sourceNodeId}:${l.targetNodeId}`, `${l.targetNodeId}:${l.sourceNodeId}`]),
  )
  const cx = 134
  const cy = 62
  const rx = 92
  const ry = 42
  const neighbors = others.map((n, idx) => {
    const angle = (idx / Math.max(others.length, 1)) * Math.PI * 2 - Math.PI / 2
    return {
      id: n.id,
      name: n.name,
      color: graphColorVar(n.defaultColorKey),
      x: Math.round(cx + Math.cos(angle) * rx),
      y: Math.round(cy + Math.sin(angle) * ry),
      dashed: linkPairSet.has(`${center.id}:${n.id}`),
    }
  })
  return {
    center: {
      id: center.id,
      name: center.name,
      color: graphColorVar(center.defaultColorKey),
      x: cx,
      y: cy,
    },
    neighbors,
  }
})

async function saveDescription() {
  editingDesc.value = false
  const nextVal = descDraft.value.trim() || null
  if (nextVal === (props.node.description ?? null)) return
  try {
    await updateNode.mutateAsync({
      workspaceId: props.workspaceId,
      nodeId: props.node.id,
      payload: { description: nextVal, version: props.node.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAddLink() {
  if (!linkTargetId.value || createLink.isPending.value) return
  try {
    await createLink.mutateAsync({
      workspaceId: props.workspaceId,
      args: [{ sourceNodeId: props.node.id, targetNodeId: linkTargetId.value }],
    })
    linkTargetId.value = ''
    linkPickerOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDeleteLink(linkId: UUID) {
  try {
    await deleteLink.mutateAsync({ workspaceId: props.workspaceId, args: [linkId] })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function submitResource() {
  const title = resTitle.value.trim()
  const url = resUrl.value.trim()
  if (!title || !url || createResource.isPending.value) return
  try {
    await createResource.mutateAsync({
      workspaceId: props.workspaceId,
      args: [{ nodeId: props.node.id, title, url, resourceType: resType.value }],
    })
    resTitle.value = ''
    resUrl.value = ''
    resourceOpen.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDeleteResource(resourceId: UUID) {
  try {
    await deleteResource.mutateAsync({ workspaceId: props.workspaceId, args: [resourceId] })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <div class="node-overview-grid">
    <!-- Left main column -->
    <div class="node-overview-main">
      <!-- 板块简介 -->
      <section class="overview-section">
        <div class="overview-section-head">
          <h2>板块简介</h2>
          <button
            v-if="!editingDesc"
            type="button"
            class="wb-icon size-6!"
            aria-label="编辑板块简介"
            @click="editingDesc = true"
          >
            <Pencil class="size-3.5" />
          </button>
        </div>

        <div v-if="editingDesc" class="mt-2 grid gap-2">
          <WikilinkTextarea
            v-model="descDraft"
            :nodes="flatNodes"
            :rows="3"
            aria-label="编辑板块简介"
            placeholder="简述该板块的核心目标与知识范围，输入 [[ 可引用其它板块…"
            @save="saveDescription"
            @cancel="editingDesc = false; descDraft = node.description ?? ''"
          />
          <div class="flex justify-end gap-2">
            <button type="button" class="wb-button" @click="editingDesc = false; descDraft = node.description ?? ''">
              取消
            </button>
            <button type="button" class="wb-button wb-primary" @click="saveDescription">保存</button>
          </div>
        </div>
        <div
          v-else
          class="mt-2 cursor-text rounded-md p-1.5 -m-1.5 hover:bg-[var(--bg-surface-hover)]"
          @click="editingDesc = true"
        >
          <WikilinkText
            :text="node.description"
            :nodes="flatNodes"
            empty-placeholder="点击添加板块简介，记录学习目标与核心要点…"
          />
        </div>
      </section>

      <!-- 知识结构（子板块 + 内部关联板块） -->
      <section class="overview-section">
        <div class="overview-section-head">
          <h2>知识结构</h2>
          <button
            type="button"
            class="wb-button"
            @click="linkPickerOpen = !linkPickerOpen"
          >
            <Plus class="size-3.5" /> 关联板块
          </button>
        </div>

        <div v-if="childCards.length" class="mt-3 grid gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
          <button
            v-for="item in childCards"
            :key="item.node.id"
            type="button"
            class="subnode-card"
            @click="router.push({ name: 'node', params: { nodeId: item.node.id } })"
          >
            <div class="flex items-center gap-2">
              <span class="status-dot" :style="{ backgroundColor: item.colorVar }" />
              <span class="truncate font-medium text-[var(--text-primary)]">{{ item.node.name }}</span>
            </div>
            <p v-if="item.node.description" class="mt-1.5 line-clamp-2 text-xs text-[var(--text-muted)]">
              {{ item.node.description }}
            </p>
            <span class="mt-2 block text-xs tabular-nums text-[var(--text-muted)]">
              {{ item.taskCount }} 项任务
            </span>
          </button>
        </div>

        <!-- Internal node links -->
        <ul v-if="resolvedLinks.length" class="mt-3 grid gap-1">
          <li
            v-for="link in resolvedLinks"
            :key="link.linkId"
            class="overview-link-row"
          >
            <button
              type="button"
              class="flex min-w-0 flex-1 items-center gap-2 text-left"
              @click="router.push({ name: 'node', params: { nodeId: link.nodeId } })"
            >
              <Link2 class="size-3.5 shrink-0 text-[var(--text-muted)]" />
              <span class="truncate text-[var(--text-primary)]">{{ link.name }}</span>
              <span class="ml-auto shrink-0 text-xs text-[var(--text-muted)]">关联板块</span>
              <ArrowUpRight class="size-3.5 shrink-0 text-[var(--text-muted)]" />
            </button>
            <button
              type="button"
              class="wb-icon size-6!"
              :aria-label="`移除关联 ${link.name}`"
              @click="handleDeleteLink(link.linkId)"
            >
              <X class="size-3.5" />
            </button>
          </li>
        </ul>

        <p v-if="!childCards.length && !resolvedLinks.length && !linkPickerOpen" class="mt-2 text-xs text-[var(--text-muted)]">
          暂无子板块或内部关联板块
        </p>

        <form v-if="linkPickerOpen" class="mt-3 flex flex-wrap gap-2" @submit.prevent="handleAddLink">
          <select v-model="linkTargetId" class="wb-field min-w-[200px] flex-1" aria-label="选择同空间关联板块">
            <option value="">选择同空间关联板块…</option>
            <option v-for="row in availableNodesForLink" :key="row.id" :value="row.id">{{ row.pathLabel }}</option>
          </select>
          <button type="submit" class="wb-button wb-primary" :disabled="!linkTargetId || createLink.isPending.value">
            添加关联
          </button>
        </form>
      </section>

      <!-- 学习资料 -->
      <section class="overview-section">
        <div class="overview-section-head">
          <h2>学习资料</h2>
          <button type="button" class="wb-button" @click="resourceOpen = !resourceOpen">
            <Plus class="size-3.5" /> 添加资料
          </button>
        </div>

        <ul v-if="resources.length" class="mt-2 grid gap-1">
          <li v-for="res in resources" :key="res.id" class="overview-link-row">
            <a
              :href="res.url"
              target="_blank"
              rel="noopener noreferrer"
              class="flex min-w-0 flex-1 items-center gap-2"
            >
              <component
                :is="res.resourceType === 'note' ? FileText : Globe"
                class="size-3.5 shrink-0 text-[var(--text-muted)]"
              />
              <span class="truncate text-[var(--text-primary)]">{{ res.title }}</span>
              <span class="ml-auto shrink-0 text-xs text-[var(--text-muted)]">
                {{ res.resourceType === 'note' ? '笔记' : '外部链接' }}
              </span>
              <ArrowUpRight class="size-3.5 shrink-0 text-[var(--text-muted)]" />
            </a>
            <button
              type="button"
              class="wb-icon size-6!"
              :aria-label="`移除资料 ${res.title}`"
              @click="handleDeleteResource(res.id)"
            >
              <X class="size-3.5" />
            </button>
          </li>
        </ul>
        <p v-else-if="!resourceOpen" class="mt-2 text-xs text-[var(--text-muted)]">暂无外部链接或学习笔记</p>

        <form v-if="resourceOpen" class="mt-3 grid gap-2 sm:grid-cols-[1fr_1fr_auto_auto]" @submit.prevent="submitResource">
          <input v-model="resTitle" class="wb-field" placeholder="资料或笔记标题" required aria-label="资料标题" />
          <input v-model="resUrl" type="url" class="wb-field" placeholder="https://…" required aria-label="资料链接" />
          <select v-model="resType" class="wb-field" aria-label="资料类型">
            <option value="link">外部链接</option>
            <option value="note">笔记</option>
          </select>
          <button type="submit" class="wb-button wb-primary" :disabled="createResource.isPending.value">保存</button>
        </form>
      </section>

      <!-- 反向引用 Backlinks -->
      <section class="overview-section">
        <div class="overview-section-head">
          <h2>反向引用</h2>
          <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">
            {{ backlinkTasks.length + backlinkNodes.length }}
          </span>
        </div>

        <ul v-if="backlinkTasks.length || backlinkNodes.length" class="mt-2 grid gap-1">
          <li v-for="task in backlinkTasks" :key="`t-${task.id}`" class="overview-link-row">
            <button
              type="button"
              class="flex min-w-0 flex-1 items-center gap-2 text-left"
              @click="emit('openTask', task.id)"
            >
              <ListTodo class="size-3.5 shrink-0 text-[var(--text-muted)]" />
              <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ task.identifier }}</span>
              <span class="truncate text-[var(--text-primary)]">{{ task.title }}</span>
              <span class="ml-auto shrink-0 rounded border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-muted)]">
                [[{{ node.name }}]]
              </span>
            </button>
          </li>
          <li v-for="bn in backlinkNodes" :key="`n-${bn.id}`" class="overview-link-row">
            <button
              type="button"
              class="flex min-w-0 flex-1 items-center gap-2 text-left"
              @click="router.push({ name: 'node', params: { nodeId: bn.id } })"
            >
              <BookOpen class="size-3.5 shrink-0 text-[var(--text-muted)]" />
              <span class="truncate text-[var(--text-primary)]">{{ bn.name }}</span>
              <span class="text-xs text-[var(--text-muted)]">· {{ bn.sourceType === 'mention' ? '板块说明提及' : '关联板块' }}</span>
              <span class="ml-auto shrink-0 rounded border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-muted)]">
                [[{{ node.name }}]]
              </span>
            </button>
          </li>
        </ul>
        <p v-else class="mt-2 text-xs text-[var(--text-muted)]">暂无任务或板块引用 [[{{ node.name }}]]</p>
      </section>
    </div>

    <!-- Right sidebar column -->
    <aside class="node-overview-aside">
      <!-- 五色分段进度卡 -->
      <section class="aside-card">
        <h3 class="text-sm font-semibold text-[var(--text-primary)]">任务进度</h3>
        <div class="mt-3 flex items-baseline gap-1.5 font-mono tabular-nums">
          <span class="text-[28px] leading-none font-semibold text-[var(--text-primary)]">{{ progressStats.done }}</span>
          <span class="text-lg text-[var(--text-muted)]">/</span>
          <span class="text-[22px] leading-none font-semibold text-[var(--text-secondary)]">{{ progressStats.effective }}</span>
        </div>
        <p class="mt-1 text-xs text-[var(--text-muted)]">项任务已完成</p>

        <!-- 5-color proportional bar -->
        <div class="progress-bar mt-3" role="img" :aria-label="`已完成 ${progressStats.done} / ${progressStats.effective}`">
          <template v-if="progressStats.totalForBar > 0">
            <span
              v-for="seg in progressStats.segments"
              :key="seg.key"
              class="progress-bar-seg"
              :style="{ width: seg.width, backgroundColor: seg.color }"
            />
          </template>
          <span v-else class="progress-bar-seg w-full bg-[var(--border-subtle)]" />
        </div>

        <dl class="mt-3 grid gap-1.5 text-xs">
          <div class="flex items-center justify-between">
            <dt class="flex items-center gap-2 text-[var(--text-secondary)]">
              <span class="status-dot bg-[var(--status-blue)]" /> 进行中
            </dt>
            <dd class="font-mono tabular-nums text-[var(--text-primary)]">{{ progressStats.inProgress }}</dd>
          </div>
          <div class="flex items-center justify-between">
            <dt class="flex items-center gap-2 text-[var(--text-secondary)]">
              <span class="status-dot bg-[var(--status-yellow)]" /> 待验收
            </dt>
            <dd class="font-mono tabular-nums text-[var(--text-primary)]">{{ progressStats.review }}</dd>
          </div>
          <div class="flex items-center justify-between">
            <dt class="flex items-center gap-2 text-[var(--text-secondary)]">
              <span class="status-dot bg-[var(--status-gray)]" /> 待办
            </dt>
            <dd class="font-mono tabular-nums text-[var(--text-primary)]">{{ progressStats.todo }}</dd>
          </div>
          <div class="flex items-center justify-between">
            <dt class="flex items-center gap-2 text-[var(--text-secondary)]">
              <span class="status-dot bg-[var(--border-strong)]" /> 待整理
            </dt>
            <dd class="font-mono tabular-nums text-[var(--text-primary)]">{{ progressStats.backlog }}</dd>
          </div>
          <div class="flex items-center justify-between">
            <dt class="flex items-center gap-2 text-[var(--text-secondary)]">
              <span class="status-dot bg-[var(--status-green)]" /> 已完成
            </dt>
            <dd class="font-mono tabular-nums text-[var(--text-primary)]">{{ progressStats.done }}</dd>
          </div>
        </dl>

        <p class="mt-3 text-[11px] leading-4 text-[var(--text-muted)]">
          含未决定 Backlog 的板块不会显示为绿色。
        </p>

        <button
          type="button"
          class="wb-row mt-3 w-full border-t border-[var(--border-subtle)] pt-2.5 text-xs"
          @click="emit('switchToTasks')"
        >
          <ListTodo class="size-3.5" /> 查看全部任务
        </button>
      </section>

      <!-- 局部伴随图谱（1 跳 / 2 跳）容器 -->
      <section class="aside-card">
        <div class="flex items-center justify-between gap-2">
          <h3 class="text-sm font-semibold text-[var(--text-primary)]">局部伴随图谱</h3>
          <div class="segmented-toggle" role="group" aria-label="图谱跳数">
            <button type="button" :aria-pressed="depth === 1" @click="depth = 1">1 跳</button>
            <button type="button" :aria-pressed="depth === 2" @click="depth = 2">2 跳</button>
          </div>
        </div>

        <div class="local-graph-preview mt-3">
          <svg
            v-if="localGraphPreview.center"
            viewBox="0 0 268 124"
            class="h-[124px] w-full"
            role="img"
            :aria-label="`${node.name} ${depth} 跳局部图谱预览`"
          >
            <line
              v-for="nb in localGraphPreview.neighbors"
              :key="`edge-${nb.id}`"
              :x1="localGraphPreview.center.x"
              :y1="localGraphPreview.center.y"
              :x2="nb.x"
              :y2="nb.y"
              stroke="var(--border-strong)"
              stroke-width="1"
              :stroke-dasharray="nb.dashed ? '4 3' : undefined"
            />
            <g
              v-for="nb in localGraphPreview.neighbors"
              :key="`node-${nb.id}`"
              class="cursor-pointer"
              @click="router.push({ name: 'node', params: { nodeId: nb.id } })"
            >
              <circle :cx="nb.x" :cy="nb.y" r="4" :fill="nb.color" />
              <text
                :x="nb.x"
                :y="nb.y + 14"
                text-anchor="middle"
                fill="var(--text-muted)"
                font-size="10"
              >
                {{ nb.name.length > 8 ? `${nb.name.slice(0, 7)}…` : nb.name }}
              </text>
            </g>
            <circle
              :cx="localGraphPreview.center.x"
              :cy="localGraphPreview.center.y"
              r="5.5"
              :fill="localGraphPreview.center.color"
            />
            <text
              :x="localGraphPreview.center.x"
              :y="localGraphPreview.center.y + 16"
              text-anchor="middle"
              fill="var(--text-primary)"
              font-size="11"
              font-weight="500"
            >
              {{ localGraphPreview.center.name.length > 10 ? `${localGraphPreview.center.name.slice(0, 9)}…` : localGraphPreview.center.name }}
            </text>
          </svg>
          <p v-else class="py-8 text-center text-xs text-[var(--text-muted)]">暂无邻接板块</p>
        </div>

        <div v-if="localGraphPreview.neighbors.length" class="mt-2 flex flex-wrap gap-1.5">
          <button
            v-for="nb in localGraphPreview.neighbors"
            :key="nb.id"
            type="button"
            class="wb-badge hover:bg-[var(--bg-surface-hover)] text-[11px]!"
            @click="router.push({ name: 'node', params: { nodeId: nb.id } })"
          >
            {{ nb.name }}
          </button>
        </div>
      </section>

      <!-- 所属路径 -->
      <section class="aside-card">
        <h3 class="text-sm font-semibold text-[var(--text-primary)]">所属路径</h3>
        <div class="mt-2.5 grid gap-1.5 text-xs text-[var(--text-secondary)]">
          <p class="truncate">{{ workspace?.name ?? '学习空间' }} / {{ nodePath }}</p>
          <RouterLink to="/" class="wb-row -mx-1.5 text-xs">
            <Network class="size-3.5" /> 返回板块图谱
          </RouterLink>
        </div>
      </section>
    </aside>
  </div>
</template>
