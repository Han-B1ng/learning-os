<script setup lang="ts">
import { computed } from 'vue'
import {
  ArrowRightLeft,
  ChevronDown,
  ChevronRight,
  Folder,
  FolderOpen,
  Pencil,
  Plus,
} from 'lucide-vue-next'
import type { KnowledgeTreeNodeResponse } from '@/api/types'
import { useWorkbenchStore } from '@/stores/workbench'

defineOptions({
  name: 'KnowledgeTreeItem',
})

const props = defineProps<{
  node: KnowledgeTreeNodeResponse
  depth: number
}>()

const emit = defineEmits<{
  (e: 'select', node: KnowledgeTreeNodeResponse): void
  (e: 'create-child', parent: KnowledgeTreeNodeResponse): void
  (e: 'rename', node: KnowledgeTreeNodeResponse): void
  (e: 'move', node: KnowledgeTreeNodeResponse): void
}>()

const store = useWorkbenchStore()

const hasChildren = computed(() => (props.node.children?.length ?? 0) > 0)
const isExpanded = computed(() => store.isNodeExpanded(props.node.id))
const isSelected = computed(() => store.selectedNodeId === props.node.id)
</script>

<template>
  <div role="treeitem" :aria-expanded="hasChildren ? isExpanded : undefined">
    <div
      class="group flex items-center gap-1 rounded-md pr-1 py-1 text-xs transition-colors"
      :class="
        isSelected
          ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)] font-medium'
          : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]'
      "
      :style="{ paddingLeft: `${8 + depth * 14}px` }"
    >
      <button
        type="button"
        class="flex h-4 w-4 shrink-0 items-center justify-center rounded text-[var(--text-muted)] hover:text-[var(--text-primary)]"
        :class="hasChildren ? 'visible' : 'invisible'"
        :aria-label="isExpanded ? '折叠子节点' : '展开子节点'"
        @click.stop="store.toggleNodeExpanded(node.id)"
      >
        <ChevronDown v-if="isExpanded" class="h-3 w-3" />
        <ChevronRight v-else class="h-3 w-3" />
      </button>

      <button
        type="button"
        class="flex min-w-0 flex-1 items-center gap-1.5 text-left"
        @click="emit('select', node)"
      >
        <FolderOpen
          v-if="hasChildren && isExpanded"
          class="h-3.5 w-3.5 shrink-0 text-[var(--text-muted)]"
        />
        <Folder v-else class="h-3.5 w-3.5 shrink-0 text-[var(--text-muted)]" />
        <span class="truncate">{{ node.name }}</span>
      </button>

      <!-- Row hover/focus actions -->
      <div
        class="flex shrink-0 items-center gap-0.5 opacity-0 transition-opacity group-hover:opacity-100 group-focus-within:opacity-100"
      >
        <button
          type="button"
          class="flex h-5 w-5 items-center justify-center rounded text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          title="新建子板块"
          aria-label="新建子板块"
          @click.stop="emit('create-child', node)"
        >
          <Plus class="h-3 w-3" />
        </button>
        <button
          type="button"
          class="flex h-5 w-5 items-center justify-center rounded text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          title="重命名板块"
          aria-label="重命名板块"
          @click.stop="emit('rename', node)"
        >
          <Pencil class="h-3 w-3" />
        </button>
        <button
          type="button"
          class="flex h-5 w-5 items-center justify-center rounded text-[var(--text-muted)] hover:bg-[var(--bg-surface)] hover:text-[var(--text-primary)]"
          title="移动板块归属"
          aria-label="移动板块归属"
          @click.stop="emit('move', node)"
        >
          <ArrowRightLeft class="h-3 w-3" />
        </button>
      </div>
    </div>

    <div v-if="hasChildren && isExpanded" role="group">
      <KnowledgeTreeItem
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        :depth="depth + 1"
        @select="emit('select', $event)"
        @create-child="emit('create-child', $event)"
        @rename="emit('rename', $event)"
        @move="emit('move', $event)"
      />
    </div>
  </div>
</template>
