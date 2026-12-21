<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { computed, ref, useId } from 'vue'
import { ChevronDown, ChevronRight, MoreHorizontal } from 'lucide-vue-next'
import { prefetchNodeData } from '@/api/queries'
import type { GraphColorKey, KnowledgeTreeNodeResponse, UUID } from '@/api/types'
import { prefetchRouteByName } from '@/router/routeLoaders'
import { useWorkbenchStore } from '@/stores/workbench'
import { iconCatalog, parseIcon } from '@/modules/workbench/iconCatalog'
import { treeColorLabels, treeIconColor } from './treeColors'

export type TreeAction = 'create' | 'rename' | 'move' | 'favorite' | 'archive' | 'unarchive' | 'trash'

const props = defineProps<{
  node: KnowledgeTreeNodeResponse
  depth: number
  colors: ReadonlyMap<UUID, GraphColorKey>
  workspaceId?: UUID
  readOnly?: boolean
}>()
const emit = defineEmits<{ action: [action: TreeAction, node: KnowledgeTreeNodeResponse] }>()

const store = useWorkbenchStore()
const queryClient = useQueryClient()

function prefetchCurrentNode() {
  prefetchRouteByName('node')
  prefetchNodeData(queryClient, props.workspaceId ?? store.activeWorkspaceId, props.node.id, hasChildren.value)
}
const menuId = useId()
const menu = ref<HTMLDivElement | null>(null)
const icon = computed(() => parseIcon(props.node.icon, 'box'))
const color = computed(() => props.colors.get(props.node.id) ?? 'gray')
const isArchived = computed(() => Boolean(props.node.archivedAt))
const hasChildren = computed(() => Boolean(props.node.children?.length))
const expanded = computed(() => store.expandedNodeIds[props.node.id] ?? (props.depth === 0))
const actions = computed<{ id: TreeAction; title: string }[]>(() => {
  if (isArchived.value) {
    return [
      { id: 'unarchive', title: '取消归档' },
      { id: 'move', title: '移动板块' },
      { id: 'trash', title: '移入回收站' },
    ]
  }
  return [
    { id: 'favorite', title: props.node.isFavorite ? '取消收藏' : '收藏板块' },
    { id: 'create', title: '新建子板块' },
    { id: 'rename', title: '编辑名称与图标' },
    { id: 'move', title: '移动板块' },
    { id: 'archive', title: '归档板块' },
    { id: 'trash', title: '移入回收站' },
  ]
})

function run(action: TreeAction) {
  menu.value?.hidePopover()
  emit('action', action, props.node)
}
</script>

<template>
  <li>
    <div
      class="tree-row group"
      :class="{ 'is-current': $route.params.nodeId === node.id || ($route.name === 'graph' && store.selectedNodeId === node.id) }"
      :style="{ paddingInlineStart: `${Math.min(depth, 8) * 12}px` }"
    >
      <RouterLink
        class="wb-row truncate"
        :class="{ 'opacity-60': isArchived }"
        :to="{ name: 'node', params: { nodeId: node.id } }"
        :title="isArchived ? `${node.name}（已归档）` : node.name"
        @mouseenter="prefetchCurrentNode"
        @focus="prefetchCurrentNode"
      >
        <component :is="iconCatalog[icon.iconKey]" class="size-4 shrink-0"
          :style="{ color: treeIconColor(color, icon.colorKey) }" role="img" :aria-label="treeColorLabels[color]" />
        <span class="truncate">{{ node.name }}</span>
        <span
          v-if="isArchived"
          class="ml-1 shrink-0 rounded border border-[var(--border-subtle)] px-1 text-[10px] leading-4 text-[var(--text-muted)]"
        >
          已归档
        </span>
      </RouterLink>
      <button
        v-if="hasChildren"
        :aria-expanded="expanded"
        :aria-label="`${expanded ? '折叠' : '展开'}${node.name}`"
        type="button"
        class="wb-icon"
        @click="store.setNodeExpanded(node.id, !expanded)"
      >
        <ChevronDown v-if="expanded" class="size-3.5" />
        <ChevronRight v-else class="size-3.5" />
      </button>
      <button v-if="!readOnly" type="button" class="wb-icon tree-extra ml-auto" :aria-label="`${node.name}操作`" :popovertarget="menuId">
        <MoreHorizontal class="size-4" />
      </button>
      <div :id="menuId" ref="menu" popover class="wb-popover">
        <button v-for="action in actions" :key="action.id" type="button" class="wb-row w-full" @click="run(action.id)">
          {{ action.title }}
        </button>
      </div>
    </div>
    <ul v-if="hasChildren && expanded">
      <KnowledgeTreeItem
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        :depth="depth + 1"
        :colors="colors"
        :workspace-id="workspaceId"
        :read-only="readOnly"
        @action="(action, target) => emit('action', action, target)"
      />
    </ul>
  </li>
</template>
