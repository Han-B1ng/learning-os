<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import {
  ArrowUpRight,
  BookOpen,
  FileText,
  Globe,
  Link2,
  ListTodo,
  Box,
  Star,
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
import LocalGraphCanvas from '@/modules/graph/LocalGraphCanvas.vue'
import { splitNodeDescription } from './nodeDescription'
import { graphColorVar } from '@/modules/tasks/taskGrouping'
import MarkdownContent from '@/modules/tasks/MarkdownContent.vue'
import { safeHttpUrl } from '@/modules/tasks/markdown'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import EntityActivity from '@/modules/audit/EntityActivity.vue'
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
  mode: 'document' | 'inspector'
  tasksActive?: boolean
  filteredNodeId?: UUID | null
}>()

const emit = defineEmits<{
  switchToActivity: []
  filterNode: [id: UUID | null]
  openTask: [taskId: UUID]
}>()

const router = useRouter()
const store = useWorkbenchStore()

const nodeId = computed(() => props.node.id)
const depth = ref<1 | 2>(1)

const nodeLinksQuery = useNodeLinksQuery(() => props.workspaceId, nodeId)
const resourcesQuery = useResourcesQuery(() => props.workspaceId, () => ({ nodeId: props.node.id }))
const backlinksQuery = useBacklinksQuery(() => props.workspaceId, () => props.mode === 'document' ? nodeId.value : null)
const localGraphQuery = useLocalGraphQuery(() => props.workspaceId, () => props.mode === 'inspector' ? nodeId.value : null, () => ({ depth: depth.value }))

const updateNode = useUpdateNodeMutation()
const createLink = useCreateLinkMutation()
const deleteLink = useDeleteLinkMutation()
const createResource = useCreateResourceMutation()
const deleteResource = useDeleteResourceMutation()

// Description editing
const editingDesc = ref(false)
const descDraft = ref('')
const rename = ref(false)
const nameDraft = ref('')
const nameInput = ref<HTMLInputElement>()
const statusLabel = computed(() => ({
  blue: '进行中', yellow: '待验收', green: '全部完成', purple: '部分完成', gray: '未开始',
})[props.graphNode?.defaultColorKey ?? 'gray'])
const displayedStatus = computed(() => props.graphNode ? statusLabel.value : '暂无统计')
const parent = computed(() => props.flatNodes.find((item) => item.id === props.node.parentId))
const parsedDescription = computed(() => splitNodeDescription(props.node.description))
const summary = computed(() => parsedDescription.value.summary)
const descriptionRest = computed(() => parsedDescription.value.rest)
function startRename() {
  nameDraft.value = props.node.name
  rename.value = true
  void nextTick(() => nameInput.value?.focus())
}
async function updateIdentity(patch: { name?: string; isFavorite?: boolean }) {
  if (updateNode.isPending.value) return
  try {
    await updateNode.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.node.id,
      payload: { ...patch, version: props.node.version } })
    rename.value = false
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
function saveName() {
  const name = nameDraft.value.trim()
  if (name && name !== props.node.name) void updateIdentity({ name })
  else rename.value = false
}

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
    rename.value = false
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
    const total = stat?.effectiveTaskCount ?? 0
    return {
      node: child,
      colorVar: graphColorVar(stat?.defaultColorKey),
      taskCount: total,
      completion: total > 0 ? Math.round(((stat?.doneCount ?? 0) / total) * 100) : null,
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

// Neighbor list for quick jump pills beneath G6 local graph
const localGraphNeighbors = computed(() => {
  const data = localGraphQuery.data.value
  if (!data) return []
  return data.nodes.filter((n) => n.id !== data.centerNodeId).slice(0, 8)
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
  if (!safeHttpUrl(url)) { store.pushToast('请输入 HTTP 或 HTTPS 链接', 'error'); return }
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
  <article v-if="mode === 'document'" class="los-node-document">
    <div class="los-node-symbol" :style="{ '--node-ink': graphColorVar(graphNode?.defaultColorKey) }"><Box class="size-5" /></div>
    <div class="los-title-row">
      <form v-if="rename" class="min-w-0 flex-1" @submit.prevent="saveName">
        <input ref="nameInput" v-model="nameDraft" required maxlength="120" class="wb-field w-full" aria-label="板块名称"
          @blur="saveName" @keydown.esc.prevent="rename = false" />
      </form>
      <h1 v-else><button type="button" title="重命名板块" @click="startRename">{{ node.name }}</button></h1>
      <button type="button" class="wb-icon" :aria-pressed="node.isFavorite" aria-label="星标收藏板块"
        @click="updateIdentity({ isFavorite: !node.isFavorite })"><Star class="size-4" :class="{ 'fill-current': node.isFavorite }" /></button>
    </div>
    <MarkdownContent v-if="summary" class="los-document-summary" :text="summary"
      :nodes="flatNodes" @open-task="emit('openTask', $event)" />

    <dl class="los-document-meta">
      <div><dt>属性</dt><dd>
        <span class="wb-badge"><span class="status-dot" :style="{ backgroundColor: graphColorVar(graphNode?.defaultColorKey) }" /> {{ displayedStatus }}</span>
        <span v-if="graphNode" class="los-muted">{{ progressStats.effective }} 项有效任务</span>
        <span v-if="node.isFavorite" class="los-muted">已收藏</span>
      </dd></div>
      <div><dt>路径与关联</dt><dd>
        <RouterLink v-if="parent" class="wikilink-pill" :to="{ name: 'node', params: { nodeId: parent.id } }">{{ parent.name }}</RouterLink>
        <span v-for="link in resolvedLinks" :key="link.linkId" class="los-linked-chip">
          <RouterLink class="wikilink-pill" :to="{ name: 'node', params: { nodeId: link.nodeId } }"><Link2 class="size-3" /> {{ link.name }}</RouterLink>
          <button class="wb-icon size-5!" type="button" :aria-label="'移除关联 ' + link.name" @click="handleDeleteLink(link.linkId)"><X class="size-3" /></button>
        </span>
        <button type="button" class="wb-button" :aria-expanded="linkPickerOpen" @click="linkPickerOpen = !linkPickerOpen"><Plus class="size-3.5" /> 关联板块</button>
      </dd></div>
      <div><dt>学习资料</dt><dd>
        <a v-for="item in resources" :key="item.id" class="wikilink-pill" :href="safeHttpUrl(item.url)" target="_blank" rel="noopener noreferrer">
          <FileText class="size-3" /> {{ item.title }}
        </a>
        <button type="button" class="wb-button" :aria-expanded="resourceOpen" @click="resourceOpen = !resourceOpen">
          <Plus class="size-3.5" /> 添加资料或链接…
        </button>
      </dd></div>
    </dl>
    <form v-if="linkPickerOpen" class="los-inline-form" @submit.prevent="handleAddLink">
      <ChoiceMenu v-model="linkTargetId" label="选择同空间关联板块" :options="availableNodesForLink.map((row) => ({ value: row.id, label: row.pathLabel }))" />
      <button type="submit" class="wb-button wb-outlined" :disabled="!linkTargetId || createLink.isPending.value">添加关联</button>
    </form>
    <div v-if="resourceOpen" class="los-resource-edit">
        <ul v-if="resources.length" class="mt-2 grid gap-1">
          <li v-for="res in resources" :key="res.id" class="overview-link-row">
            <a
              :href="safeHttpUrl(res.url)"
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

        <form v-if="resourceOpen" class="mt-3 grid gap-2 sm:grid-cols-[1fr_1fr_auto_auto]" @submit.prevent="submitResource">
          <input v-model="resTitle" class="wb-field" placeholder="资料或笔记标题" required aria-label="资料标题" />
          <input v-model="resUrl" type="url" class="wb-field" placeholder="https://…" required aria-label="资料链接" />
          <ChoiceMenu v-model="resType" label="资料类型" :options="[{value:'link',label:'外部链接'},{value:'note',label:'笔记'}]" />
          <button type="submit" class="wb-button wb-primary" :disabled="createResource.isPending.value">保存</button>
        </form>

    </div>
    <EntityActivity mode="summary" entity-type="knowledge_node" :workspace-id="workspaceId" :entity-id="node.id"
      :nodes="flatNodes" @open-task="emit('openTask', $event)" />
    <details class="los-doc-section" open>
      <summary>板块说明</summary>
      <button v-if="!editingDesc" class="wb-button los-description-edit" type="button" @click="editingDesc = true"><Pencil class="size-3.5" /> 编辑</button>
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
          class="los-document-body"
        >
          <MarkdownContent show-outline @open-task="emit('openTask', $event)"
            :text="descriptionRest"
            :nodes="flatNodes"
            :empty-placeholder="summary ? '点击编辑补充详细大纲…' : '暂无板块说明'"
          />
        </div>

    </details>
      <!-- 反向引用 Backlinks -->
      <section class="los-doc-section">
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

  </article>
  <aside v-else class="los-inspector" aria-label="板块属性栏">
    <details open class="los-inspector-section">
      <summary>属性</summary>
      <dl class="los-property-list">
        <div><dt>状态</dt><dd><span class="status-dot" :style="{backgroundColor: graphColorVar(graphNode?.defaultColorKey)}" /> {{ displayedStatus }}</dd></div>
        <div><dt>所属路径</dt><dd :title="nodePath">{{ workspace?.name ?? '学习空间' }} / {{ nodePath }}</dd></div>
        <div><dt>子板块</dt><dd>{{ childCards.length }}</dd></div>
        <div><dt>关联</dt><dd>{{ resolvedLinks.length }}</dd></div>
      </dl>
    </details>
    <details open class="los-inspector-section">
      <summary>子板块</summary>
      <p v-if="!childCards.length" class="los-muted">暂无直属子板块</p>
      <div v-for="item in childCards" :key="item.node.id" class="los-child">
        <button type="button" class="wb-row min-w-0 flex-1" :aria-pressed="tasksActive ? filteredNodeId === item.node.id : undefined"
          @click="tasksActive ? emit('filterNode', item.node.id) : router.push({ name: 'node', params: { nodeId: item.node.id } })">
          <span class="status-dot" :style="{ backgroundColor: item.colorVar }" />
          <span class="truncate">{{ item.node.name }}</span>
          <span class="los-muted ml-auto shrink-0">{{ item.completion === null ? '—' : item.completion + '%' }} / {{ item.taskCount }}</span>
        </button>
        <button v-if="tasksActive && filteredNodeId === item.node.id" type="button" class="wb-button"
          @click="emit('filterNode', null)">清除</button>
      </div>
    </details>
    <details open class="los-inspector-section">
      <summary>进度与局部图谱</summary>
      <dl v-if="graphNode" class="los-progress">
        <div><dt>总任务</dt><dd>{{ progressStats.effective }}</dd></div>
        <div><dt>进行中</dt><dd>{{ progressStats.inProgress }}</dd></div>
        <div><dt>已完成</dt><dd>{{ progressStats.done }}</dd></div>
      </dl>
      <div v-if="graphNode" class="progress-bar" role="img" :aria-label="`已完成 ${progressStats.done} / ${progressStats.effective}`">
        <span v-for="seg in progressStats.segments" :key="seg.key" class="progress-bar-seg"
          :style="{ width: seg.width, backgroundColor: seg.color }" />
      </div>
      <div class="los-section-title mt-3">
        <span class="los-muted">局部图谱</span>
        <div class="segmented-toggle" role="group" aria-label="图谱跳数">
          <button type="button" :aria-pressed="depth === 1" @click="depth = 1">1 跳</button>
          <button type="button" :aria-pressed="depth === 2" @click="depth = 2">2 跳</button>
        </div>
      </div>
      <LocalGraphCanvas :data="localGraphQuery.data.value ?? null" :theme="store.resolvedTheme"
        @navigate="(id) => router.push({ name: 'node', params: { nodeId: id } })" />
      <div v-if="localGraphNeighbors.length" class="mt-2 flex flex-wrap gap-1">
        <RouterLink v-for="neighbor in localGraphNeighbors" :key="neighbor.id" class="wikilink-pill"
          :to="{ name: 'node', params: { nodeId: neighbor.id } }">{{ neighbor.name }}</RouterLink>
      </div>
    </details>
    <details open class="los-inspector-section">
      <summary>动态</summary>
      <EntityActivity mode="preview" entity-type="knowledge_node" :workspace-id="workspaceId" :entity-id="node.id"
        :nodes="flatNodes" @view-all="emit('switchToActivity')" />
    </details>
  </aside>
</template>
