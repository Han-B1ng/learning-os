<script setup lang="ts">
import IconColorPicker from '@/components/IconColorPicker.vue'
import { iconCatalog, parseIcon } from '@/modules/workbench/iconCatalog'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'
import { Archive, ChevronDown, Plus, Star } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  prefetchNodeData,
  useArchiveNodeMutation, useCreateNodeMutation, useKnowledgeTreeQuery, useMoveNodeMutation,
  useTrashNodeMutation, useUnarchiveNodeMutation, useUpdateNodeMutation, useWorkspaceGraphQuery,
} from '@/api/queries'
import { prefetchRouteByName } from '@/router/routeLoaders'
import type { KnowledgeTreeNodeResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'
import KnowledgeTreeItem, { type TreeAction } from './KnowledgeTreeItem.vue'
import { collectDescendantIds, favoriteTreeOptions, flattenKnowledgeTree } from './treeUtils'
import { treeColorLabels, treeIconColor } from './treeColors'

const props = defineProps<{ workspaceId: UUID; readOnly?: boolean }>()

const router = useRouter()
const store = useWorkbenchStore()
const queryClient = useQueryClient()

function prefetchNode(node: KnowledgeTreeNodeResponse) {
  prefetchRouteByName('node')
  prefetchNodeData(queryClient, props.workspaceId, node.id, Boolean(node.children?.length))
}
const showArchived = ref(false)
const tree = useKnowledgeTreeQuery(() => props.workspaceId, computed(() => ({ includeArchived: showArchived.value })))
const graph = useWorkspaceGraphQuery(() => props.workspaceId, computed(() => ({ includeArchived: showArchived.value })))
const create = useCreateNodeMutation()
const update = useUpdateNodeMutation()
const move = useMoveNodeMutation()
const archive = useArchiveNodeMutation()
const unarchive = useUnarchiveNodeMutation()
const trash = useTrashNodeMutation()

const treeOpen = ref(true)
const favoritesOpen = ref(true)
const mode = ref<Exclude<TreeAction, 'favorite' | 'unarchive'> | null>(null)
const targetId = ref<UUID | null>(null)
const name = ref('')
const icon = ref<string | null>(null)
const parentId = ref('')
const error = ref('')
const busy = computed(() =>
  create.isPending.value || update.isPending.value || move.isPending.value ||
  archive.isPending.value || unarchive.isPending.value || trash.isPending.value,
)
const rows = computed(() => tree.data.value ?? [])
const flat = computed(() => flattenKnowledgeTree(rows.value))
const favorites = computed(() => favoriteTreeOptions(flat.value).filter((row) => !row.node.archivedAt))
const colors = computed(() => new Map(graph.data.value?.nodes.map((node) => [node.id, node.defaultColorKey])))
const target = computed(() => flat.value.find((row) => row.id === targetId.value)?.node)
const moveOptions = computed(() => {
  if (!target.value) return []
  const excluded = collectDescendantIds(target.value)
  excluded.add(target.value.id)
  return flat.value.filter((row) => !excluded.has(row.id) && !row.node.archivedAt)
})
const actionTitles = {
  create: '新建知识板块', rename: '编辑板块', move: '移动板块', archive: '归档知识板块', trash: '移入回收站',
}
const modalTitle = computed(() => mode.value ? actionTitles[mode.value] : '')

async function favorite(node: KnowledgeTreeNodeResponse) {
  if (busy.value || props.readOnly) return
  try {
    await update.mutateAsync({
      workspaceId: props.workspaceId,
      nodeId: node.id,
      payload: { version: node.version, isFavorite: !node.isFavorite },
    })
  } catch (problem) {
    store.pushToast(normalizeApiError(problem).message, 'error')
  }
}

async function handleUnarchive(node: KnowledgeTreeNodeResponse) {
  if (busy.value || props.readOnly) return
  try {
    await unarchive.mutateAsync({ workspaceId: props.workspaceId, args: [node.id, { version: node.version }] })
    store.pushToast(`已取消归档「${node.name}」`, 'success')
  } catch (problem) {
    store.pushToast(normalizeApiError(problem).message, 'error')
  }
}

function choose(action: TreeAction, node: KnowledgeTreeNodeResponse | null = null) {
  if (busy.value || props.readOnly) return
  if (action === 'favorite' && node) {
    void favorite(node)
    return
  }
  if (action === 'unarchive' && node) {
    void handleUnarchive(node)
    return
  }
  if (action === 'favorite' || action === 'unarchive') return
  targetId.value = node?.id ?? null
  name.value = action === 'rename' ? node?.name ?? '' : ''
  icon.value = action === 'rename' ? node?.icon ?? null : null
  parentId.value = node?.parentId ?? ''
  error.value = ''
  mode.value = action
}

async function submit() {
  const workspaceId = props.workspaceId
  const node = target.value
  if (!mode.value || busy.value || props.readOnly) return
  if (targetId.value && !node) {
    error.value = '该板块已不可用，请关闭后重试。'
    return
  }
  const label = name.value.trim()
  if ((mode.value === 'create' || mode.value === 'rename') && !label) return
  error.value = ''
  try {
    if (mode.value === 'create') {
      const created = await create.mutateAsync({ workspaceId, payload: { name: label, icon: icon.value, parentId: node?.id ?? null } })
      if (node) store.setNodeExpanded(node.id, true)
      treeOpen.value = true
      if (store.activeWorkspaceId === workspaceId) {
        void router.push({ name: 'node', params: { nodeId: created.id } })
      }
    } else if (node && mode.value === 'rename') {
      await update.mutateAsync({ workspaceId, nodeId: node.id, payload: { name: label, ...(icon.value !== node.icon ? { icon: icon.value ?? '' } : {}), version: node.version } })
    } else if (node && mode.value === 'move') {
      if (parentId.value && !moveOptions.value.some((row) => row.id === parentId.value)) {
        error.value = '请选择有效的目标板块。'
        return
      }
      await move.mutateAsync({ workspaceId, nodeId: node.id, payload: { parentId: parentId.value || null, version: node.version } })
      if (parentId.value) store.setNodeExpanded(parentId.value, true)
    } else if (node && mode.value === 'archive') {
      await archive.mutateAsync({ workspaceId, args: [node.id, { version: node.version }] })
      store.pushToast(`已归档「${node.name}」及其子板块`, 'success')
    } else if (node && mode.value === 'trash') {
      const removed = collectDescendantIds(node)
      removed.add(node.id)
      await trash.mutateAsync({ workspaceId, args: [node.id, { version: node.version }] })
      if (removed.has(store.selectedNodeId ?? '')) store.selectNode(null)
      if (removed.has(store.focusedNodeId ?? '')) store.focusNode(null)
      if (removed.has(String(router.currentRoute.value.params.nodeId ?? ''))) void router.push('/trash')
      store.pushToast(`已将「${node.name}」移入回收站`, 'success')
    }
    mode.value = null
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}

defineExpose({ openCreate: () => choose('create') })
</script>

<template>
  <section class="wb-nav-section" aria-label="收藏">
    <button type="button" class="wb-section-label" :aria-expanded="favoritesOpen" @click="favoritesOpen = !favoritesOpen">
      收藏 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !favoritesOpen }" />
    </button>
    <ul v-if="favoritesOpen">
      <li v-for="{ node, pathLabel } in favorites" :key="node.id" class="tree-row group">
        <RouterLink
          class="wb-row min-w-0 flex-1"
          :to="{ name: 'node', params: { nodeId: node.id } }"
          :title="pathLabel"
          @mouseenter="prefetchNode(node)"
          @focus="prefetchNode(node)"
        >
          <component :is="iconCatalog[parseIcon(node.icon, 'box').iconKey]" class="size-4 shrink-0"
            :style="{ color: treeIconColor(colors.get(node.id) ?? 'gray', parseIcon(node.icon, 'box').colorKey) }"
            role="img" :aria-label="treeColorLabels[colors.get(node.id) ?? 'gray']" />
          <span class="truncate">{{ node.name }}</span>
        </RouterLink>
        <button type="button" class="wb-icon tree-extra" :v-if="!readOnly" :aria-label="`取消收藏${node.name}`" :disabled="busy" @click="favorite(node)">
          <Star class="size-3.5 fill-current" />
        </button>
      </li>
    </ul>
  </section>
  <section class="wb-nav-section" aria-label="知识树">
    <div class="flex items-center justify-between">
      <button type="button" class="wb-section-label" :aria-expanded="treeOpen" @click="treeOpen = !treeOpen">
        知识树 <ChevronDown class="size-3.5" :class="{ '-rotate-90': !treeOpen }" />
      </button>
      <div class="flex items-center gap-0.5">
        <button
          type="button"
          class="wb-icon"
          :class="{ 'text-[var(--accent)]': showArchived }"
          :aria-pressed="showArchived"
          :aria-label="showArchived ? '隐藏已归档板块' : '显示已归档板块'"
          :title="showArchived ? '隐藏已归档板块' : '显示已归档板块'"
          @click="showArchived = !showArchived"
        >
          <Archive class="size-3.5" />
        </button>
        <button type="button" class="wb-icon" v-if="!readOnly" aria-label="新建顶层知识板块" :disabled="busy" @click="choose('create')"><Plus class="size-4" /></button>
      </div>
    </div>
    <template v-if="treeOpen">
      <p v-if="tree.isLoading.value" class="wb-nav-hint" role="status">加载中…</p>
      <div v-else-if="tree.isError.value && !rows.length" class="wb-nav-hint">
        知识树加载失败 <button type="button" class="wb-button" @click="tree.refetch()">重试</button>
      </div>
      <ul v-else>
        <KnowledgeTreeItem
          v-for="node in rows"
          :key="node.id"
          :node="node"
          :depth="0"
          :colors="colors"
          :workspace-id="workspaceId"
          :read-only="readOnly"
          @action="choose"
        />
        <li v-if="!rows.length" class="wb-nav-hint">暂无知识板块</li>
      </ul>
    </template>
  </section>

  <BaseModal :open="!!mode" :busy="busy" :title="modalTitle" @close="mode = null">
    <form class="grid gap-3" @submit.prevent="submit">
      <div v-if="mode === 'create' || mode === 'rename'" class="flex items-end gap-2">
        <IconColorPicker v-model="icon" fallback="box" />
        <label class="los-field flex-1">
          板块名称 <input v-model="name" class="wb-field" required maxlength="160" autofocus />
        </label>
      </div>
      <div v-else-if="mode === 'move'" class="grid gap-1">
        「{{ target?.name }}」的目标位置
        <ChoiceMenu v-model="parentId" label="目标位置" :options="[{value:'',label:'顶层'},...moveOptions.map((row) => ({value:row.id,label:row.pathLabel}))]"  />
      </div>
      <p v-else-if="mode === 'archive'">将「{{ target?.name }}」及其子板块归档？已完成任务的成果会保留在父板块统计中，归档后不可直接新建子板块或任务。</p>
      <p v-else-if="mode === 'trash'">将「{{ target?.name }}」及其子板块和任务移入回收站？</p>
      <p v-if="error" role="alert" class="wb-error">{{ error }}</p>
      <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="busy">确认</button>
    </form>
  </BaseModal>
</template>
