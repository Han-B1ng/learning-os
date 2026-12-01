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
  ArrowRight,
  CheckCircle2,
  CircleDot,
  CircleDashed,
  Clock,
  Diamond,
  Ellipsis,
  Star,
  Pencil,
  Plus,
  X,
} from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useActivitiesQuery,
  useBacklinksQuery,
  useCreateNodeMutation,
  useMoveNodeMutation,
  useTasksQuery,
  useTrashNodeMutation,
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
  WorkflowStatusCategory,
  WorkflowStatusResponse,
  KnowledgeTreeNodeResponse,
  UUID,
  WorkspaceResponse,
} from '@/api/types'
import LocalGraphCanvas from '@/modules/graph/LocalGraphCanvas.vue'
import { totalNodeProgress } from './nodeProgress'
import NodeProgressBar from './NodeProgressBar.vue'
import NodeAppearancePicker from './NodeAppearancePicker.vue'
import NodeGlyph from './NodeGlyph.vue'
import BaseModal from '@/components/BaseModal.vue'
import { collectDescendantIds } from '@/modules/tree/treeUtils'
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
  targetActivityId?: UUID
  filteredNodeId?: UUID | null
  statuses?: WorkflowStatusResponse[]
}>()

const emit = defineEmits<{
  switchToActivity: [id?: UUID]
  filterStatus: [category: WorkflowStatusCategory | null]
  createTask: [nodeId: UUID]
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
const moveNode = useMoveNodeMutation()
const createChild = useCreateNodeMutation()
const trashChild = useTrashNodeMutation()
const appearanceOpen = ref(false)
const parentOpen = ref(false)
const newParent = ref('')
const createChildOpen = ref(false)
const childName = ref('')
const childInput = ref<HTMLInputElement>()
const childAction = ref<{ kind: 'rename' | 'trash'; id: UUID }>()
const quickMenu = ref<HTMLDetailsElement>()
const childToEdit = computed(() => props.node.children.find((child) => child.id === childAction.value?.id))
const childBusy = computed(() => updateNode.isPending.value || trashChild.isPending.value)
const validParents = computed(() => {
  const invalid = collectDescendantIds(props.node)
  invalid.add(props.node.id)
  return props.flatNodes.filter((item) => !invalid.has(item.id))
})

const recent = useActivitiesQuery(() => props.workspaceId, { limit: 100 })
const relatedTasks = useTasksQuery(() => props.workspaceId, () => ({
  nodeId: props.node.id, includeSubtree: true, includeSnoozed: true,
}))
const relatedEvents = computed(() => {
  const nodes = collectDescendantIds(props.node)
  const tasks = new Set(relatedTasks.data.value?.map((task) => task.id))
  return (recent.data.value?.items ?? []).filter((event) =>
    (event.entityType === 'knowledge_node' && nodes.has(event.entityId))
    || (event.entityType === 'task' && (tasks.has(event.entityId)
      || event.summary?.nodeId === props.node.id
      || (typeof event.summary?.nodeId === 'string' && nodes.has(event.summary.nodeId)))))
})

async function saveParent() {
  const parentId = newParent.value || null
  if (moveNode.isPending.value || parentId === props.node.parentId) return
  if (parentId && !validParents.value.some((item) => item.id === parentId)) return
  try {
    await moveNode.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.node.id,
      payload: { parentId, version: props.node.version } })
    parentOpen.value = false
  } catch (error) {
    store.pushToast(normalizeApiError(error).message, 'error')
  }
}

function openChildCreate() {
  childName.value = ''
  createChildOpen.value = true
  void nextTick(() => childInput.value?.focus())
}

async function submitChild() {
  const name = childName.value.trim()
  if (!name || createChild.isPending.value) return
  try {
    await createChild.mutateAsync({ workspaceId: props.workspaceId, payload: { parentId: props.node.id, name } })
    createChildOpen.value = false
  } catch (error) {
    store.pushToast(normalizeApiError(error).message, 'error')
  }
}

const renameChildDraft = ref('')
function editChild(kind: 'rename' | 'trash', child: KnowledgeTreeNodeResponse) {
  renameChildDraft.value = child.name
  childAction.value = { kind, id: child.id }
}

async function submitChildAction() {
  const child = childToEdit.value
  const action = childAction.value
  if (!child || !action || childBusy.value) return
  try {
    if (action.kind === 'trash') {
      await trashChild.mutateAsync({ workspaceId: props.workspaceId, args: [child.id, { version: child.version }] })
      if (props.filteredNodeId === child.id) emit('filterNode', null)
    } else if (renameChildDraft.value.trim()) {
      await updateNode.mutateAsync({ workspaceId: props.workspaceId, nodeId: child.id,
        payload: { name: renameChildDraft.value.trim(), version: child.version } })
    } else return
    childAction.value = undefined
  } catch (error) {
    store.pushToast(normalizeApiError(error).message, 'error')
  }
}

function openPropertyAction(action: 'task' | 'resource' | 'link') {
  if (quickMenu.value) quickMenu.value.open = false
  if (action === 'task') emit('createTask', props.node.id)
  else if (action === 'resource') resourceOpen.value = true
  else linkPickerOpen.value = true
}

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
const statusIcon = computed(() => ({
  blue: CircleDot, yellow: Clock, green: CheckCircle2, purple: CircleDot, gray: CircleDashed,
})[props.graphNode?.defaultColorKey ?? 'gray'])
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
async function updateIdentity(patch: { name?: string; isFavorite?: boolean; icon?: string }) {
  if (updateNode.isPending.value) return
  try {
    await updateNode.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.node.id,
      payload: { ...patch, version: props.node.version } })
    rename.value = false
    appearanceOpen.value = false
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
    appearanceOpen.value = false
    parentOpen.value = false
    createChildOpen.value = false
    childAction.value = undefined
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
const meter = computed(() => props.graphNode ?? totalNodeProgress([]))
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
    <button type="button" class="los-node-symbol" :style="{ '--node-ink': graphColorVar(graphNode?.defaultColorKey) }"
      aria-label="自定义板块外观" :aria-expanded="appearanceOpen" @click="appearanceOpen = !appearanceOpen">
      <NodeGlyph :value="node.icon" :fallback="graphColorVar(graphNode?.defaultColorKey)" class="size-5" />
    </button>
    <NodeAppearancePicker v-if="appearanceOpen" class="document-appearance" :value="node.icon" :busy="updateNode.isPending.value"
      @save="updateIdentity({ icon: $event })" @cancel="appearanceOpen = false" />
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
        <span v-if="graphNode" class="los-muted">{{ meter.effectiveTaskCount }} 项有效任务</span>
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

    <section id="learning-activity" class="learning-activity" aria-label="板块学习动态">
      <EntityActivity mode="stream" entity-type="knowledge_node" :workspace-id="workspaceId" :entity-id="node.id"
        :nodes="flatNodes" :statuses="statuses" :related="relatedEvents" :target-id="targetActivityId" @open-task="emit('openTask', $event)" />
    </section>
  </article>
  <aside v-else class="los-inspector" aria-label="板块属性栏">
    <details open class="los-inspector-section inspector-card">
      <summary>属性</summary>
      <details ref="quickMenu" class="inspector-menu">
        <summary class="wb-icon" aria-label="板块快捷操作"><Plus class="size-4" /></summary>
        <div class="inspector-menu-panel">
          <button type="button" class="wb-row" @click="openPropertyAction('task')">新建任务</button>
          <button type="button" class="wb-row" @click="openPropertyAction('resource')">添加资料</button>
          <button type="button" class="wb-row" @click="openPropertyAction('link')">关联板块</button>
        </div>
      </details>
      <dl class="interactive-properties">
        <div><dt>状态</dt><dd>
          <button type="button" class="inspector-pill" @click="emit('filterStatus', null)">
            <component :is="statusIcon" class="size-4 shrink-0" :style="{ color: graphColorVar(graphNode?.defaultColorKey) }" />
            {{ displayedStatus }}
          </button>
        </dd></div>
        <div><dt>外观</dt><dd>
          <button type="button" class="inspector-pill" :aria-expanded="appearanceOpen" @click="appearanceOpen = !appearanceOpen">
            <NodeGlyph :value="node.icon" :fallback="graphColorVar(graphNode?.defaultColorKey)" class="size-4" /> 颜色与图标
          </button>
        </dd></div>
        <NodeAppearancePicker v-if="appearanceOpen" :value="node.icon" :busy="updateNode.isPending.value"
          @save="updateIdentity({ icon: $event })" @cancel="appearanceOpen = false" />
        <div><dt>父板块</dt><dd>
          <button type="button" class="inspector-pill" :aria-expanded="parentOpen" aria-label="设置父板块"
            @click="newParent = node.parentId ?? ''; parentOpen = !parentOpen">
            <Box v-if="parent" class="size-4 shrink-0" /><Plus v-else class="size-4 shrink-0" />
            <span class="truncate">{{ parent?.name ?? '设置父板块' }}</span>
          </button>
          <RouterLink v-if="parent" class="wb-icon" aria-label="跳转到父板块" :to="{ name: 'node', params: { nodeId: parent.id } }">
            <ArrowRight class="size-4" />
          </RouterLink>
        </dd></div>
        <form v-if="parentOpen" class="inspector-form" @submit.prevent="saveParent">
          <ChoiceMenu v-model="newParent" label="目标父板块" :options="[{ value: '', label: '空间顶层' }, ...validParents.map((row) => ({ value: row.id, label: row.pathLabel }))]" />
          <button type="submit" class="wb-button wb-outlined" :disabled="moveNode.isPending.value || newParent === (node.parentId ?? '')">移动板块</button>
        </form>
        <div><dt>关联板块</dt><dd>
          <RouterLink v-for="link in resolvedLinks" :key="link.linkId" class="inspector-pill" :to="{ name: 'node', params: { nodeId: link.nodeId } }">
            <Link2 class="size-3.5 shrink-0" /><span class="truncate">{{ link.name }}</span>
          </RouterLink>
          <button type="button" class="inspector-pill" :aria-expanded="linkPickerOpen" @click="linkPickerOpen = !linkPickerOpen">
            <Plus class="size-3.5" /> 添加关联
          </button>
        </dd></div>
        <form v-if="linkPickerOpen" class="inspector-form" @submit.prevent="handleAddLink">
          <ChoiceMenu v-model="linkTargetId" label="选择同空间关联板块" :options="availableNodesForLink.map((row) => ({ value: row.id, label: row.pathLabel }))" />
          <button type="submit" class="wb-button wb-outlined" :disabled="!linkTargetId || createLink.isPending.value">确认关联</button>
        </form>
        <div><dt>学习资料</dt><dd>
          <a v-for="item in resources" :key="item.id" class="inspector-pill" :href="safeHttpUrl(item.url)"
            target="_blank" rel="noopener noreferrer"><FileText class="size-3.5 shrink-0" /><span class="truncate">{{ item.title }}</span></a>
          <button type="button" class="inspector-pill" :aria-expanded="resourceOpen" @click="resourceOpen = !resourceOpen">
            <Plus class="size-3.5" /> 添加资料
          </button>
        </dd></div>
        <form v-if="resourceOpen" class="inspector-form resource-form" @submit.prevent="submitResource">
          <input v-model="resTitle" class="wb-field" placeholder="资料标题" aria-label="资料标题" maxlength="200" required />
          <input v-model="resUrl" class="wb-field" placeholder="https://…" aria-label="资料链接" type="url" maxlength="2048" required />
          <ChoiceMenu v-model="resType" label="资料类型" :options="[{value:'link',label:'外部链接'},{value:'note',label:'笔记'}]" />
          <button type="submit" class="wb-button wb-outlined" :disabled="createResource.isPending.value">添加</button>
        </form>
      </dl>
    </details>
    <details open class="los-inspector-section inspector-card">
      <summary>子板块</summary>
      <button type="button" class="wb-icon inspector-add" aria-label="新建子板块" @click="openChildCreate"><Plus class="size-4" /></button>
      <form v-if="createChildOpen" class="inspector-form child-form" @submit.prevent="submitChild">
        <input ref="childInput" v-model="childName" class="wb-field min-w-0 flex-1" placeholder="子板块名称" aria-label="子板块名称"
          maxlength="200" required @keydown.esc.prevent="createChildOpen = false" />
        <button type="submit" class="wb-button wb-outlined" :disabled="!childName.trim() || createChild.isPending.value">创建</button>
      </form>
      <button v-else-if="!childCards.length" type="button" class="inspector-pill ghost-child" @click="openChildCreate">
        <Diamond class="size-3.5" /> + 新建直属子板块
      </button>
      <div v-for="item in childCards" :key="item.node.id" class="inspector-child">
        <button type="button" class="inspector-pill child-main" :aria-pressed="tasksActive ? filteredNodeId === item.node.id : undefined"
          @click="tasksActive ? emit('filterNode', item.node.id) : router.push({ name: 'node', params: { nodeId: item.node.id } })">
          <Diamond class="size-3.5 shrink-0" :style="{ color: item.colorVar }" :class="{ 'fill-current': item.completion === 100 }" />
          <span class="truncate">{{ item.node.name }}</span>
          <span class="los-muted ml-auto shrink-0 tabular-nums">{{ item.completion === null ? '—' : item.completion + '%' }} / {{ item.taskCount }}</span>
        </button>
        <button v-if="tasksActive && filteredNodeId === item.node.id" type="button" class="wb-button" @click="emit('filterNode', null)">清除</button>
        <details class="child-menu">
          <summary class="wb-icon" :aria-label="item.node.name + ' 的操作'"><Ellipsis class="size-4" /></summary>
          <div class="inspector-menu-panel" @click="($event.currentTarget as HTMLElement).closest('details')?.removeAttribute('open')">
            <button type="button" class="wb-row" @click="editChild('rename', item.node)">重命名</button>
            <button type="button" class="wb-row" @click="emit('createTask', item.node.id)">在此子板块新建任务</button>
            <button type="button" class="wb-row wb-error" @click="editChild('trash', item.node)">移入回收站</button>
          </div>
        </details>
      </div>
    </details>
    <BaseModal :open="!!childAction" :busy="childBusy" :title="childAction?.kind === 'trash' ? '移入回收站' : '重命名子板块'" @close="childAction = undefined">
      <form class="grid gap-3" @submit.prevent="submitChildAction">
        <p v-if="childAction?.kind === 'trash'">将「{{ childToEdit?.name }}」及其子板块和任务移入回收站？</p>
        <input v-else v-model="renameChildDraft" class="wb-field" aria-label="新名称" autofocus maxlength="200" required />
        <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="childBusy || !childToEdit">确认</button>
      </form>
    </BaseModal>
    <details open class="los-inspector-section inspector-card">
      <summary>进度与局部图谱</summary>
      <div v-if="graphNode" class="progress-buttons">
        <button type="button" class="inspector-pill" @click="emit('filterStatus', null)"><span><i />总任务</span><b>{{ meter.effectiveTaskCount }}</b></button>
        <button type="button" class="inspector-pill" @click="emit('filterStatus', 'in_progress')"><span><i class="is-started" />进行中</span><b>{{ meter.inProgressCount }}</b></button>
        <button type="button" class="inspector-pill" @click="emit('filterStatus', 'done')"><span><i class="is-done" />已完成</span><b>{{ meter.doneCount }}</b></button>
      </div>
      <NodeProgressBar v-if="graphNode" :progress="meter" />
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
        :nodes="flatNodes" :statuses="statuses" :related="relatedEvents" @view-all="emit('switchToActivity', $event)" />
    </details>
  </aside>
</template>

<style scoped>
.document-appearance { width: min(100%, 290px); margin-top: 9px; }
.learning-activity { margin-top: 28px; padding-top: 14px; border-top: 1px solid var(--border-subtle); scroll-margin-block: 14px; }
.inspector-card { position: relative; }
.inspector-card > summary { min-height: 24px; padding-right: 26px; color: var(--text-secondary); }
.inspector-menu, .inspector-add { position: absolute; right: 8px; top: 7px; }
.inspector-menu summary, .child-menu summary { list-style: none; cursor: pointer; }
.inspector-menu summary::-webkit-details-marker, .child-menu summary::-webkit-details-marker { display: none; }
.inspector-menu-panel { position: absolute; top: 100%; right: 0; z-index: 3; min-width: 132px; width: max-content; max-width: 240px; display: grid; padding: 5px; background: var(--bg-surface-subtle); border: 1px solid var(--border-strong); border-radius: 12px; box-shadow: 0 8px 24px #0003; }
.interactive-properties { display: grid; gap: 4px; }
.interactive-properties > div:not(.appearance-picker) { display: grid; grid-template-columns: 64px minmax(0, 1fr); align-items: start; gap: 8px; min-height: 31px; }
.interactive-properties dt { color: var(--text-muted); font-size: 12px; padding-block: 6px; }
.interactive-properties dd { min-width: 0; display: flex; align-items: center; flex-wrap: wrap; gap: 3px; }
.inspector-pill { min-width: 0; min-height: 28px; display: inline-flex; align-items: center; gap: 5px; padding: 3px 6px; border-radius: 6px; color: var(--text-primary); font-size: 12px; text-align: left; }
.inspector-pill:hover, .inspector-pill[aria-pressed='true'] { background: var(--accent-soft); }
.inspector-form { display: flex; flex-wrap: wrap; align-items: center; gap: 5px; padding: 6px; background: var(--bg-app); border-radius: 6px; }
.resource-form input { width: 100%; }
.inspector-child { display: flex; align-items: center; gap: 2px; }
.child-main { flex: 1; }
.child-menu { position: relative; opacity: 0.45; }
.inspector-child:hover .child-menu, .inspector-child:focus-within .child-menu, .child-menu[open] { opacity: 1; }
.ghost-child { width: 100%; border: 1px dashed var(--border-strong); color: var(--text-secondary); }
.progress-buttons { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 3px; margin-bottom: 6px; }
.progress-buttons button { flex-direction: column; align-items: start; gap: 2px; }
.progress-buttons button > span { display: flex; align-items: center; gap: 4px; color: var(--text-secondary); }
.progress-buttons b { font-size: 16px; font-variant-numeric: tabular-nums; }
.progress-buttons i { width: 6px; height: 6px; border-radius: 2px; background: var(--status-gray); }
.progress-buttons i.is-started { background: var(--status-blue); }
.progress-buttons i.is-done { background: var(--status-green); }
</style>
