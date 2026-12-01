<script lang="ts">
import type { TimelineEvent } from '@/modules/audit/auditUtils'
import type { KnowledgeTreeNodeResponse } from '@/api/types'

export interface ActivityBranch {
  node: KnowledgeTreeNodeResponse
  items: TimelineEvent[]
  children: ActivityBranch[]
  count: number
  notes: number
}
</script>
<script setup lang="ts">
import { ArrowUpRight, Diamond } from 'lucide-vue-next'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import ActivityEntry from './ActivityEntry.vue'

defineProps<{
  branch: ActivityBranch
  nodes: FlatTreeOption[]
  colors: ReadonlyMap<string, string>
  statuses: ReadonlyMap<string, string>
  canOpen: (event: TimelineEvent) => boolean
}>()
const emit = defineEmits<{ open: [event: TimelineEvent]; openTask: [id: string] }>()
</script>

<template>
  <details class="activity-branch">
    <summary>
      <Diamond class="size-3.5" :style="{ color: colors.get(branch.node.id) }" aria-hidden="true" />
      <span class="flex-1 truncate">{{ branch.node.name }}</span>
      <span class="branch-count">{{ branch.count }} 条动态 · {{ branch.notes }} 条小结</span>
    </summary>
    <div class="branch-body">
      <RouterLink class="wb-button" :to="{ name: 'node', params: { nodeId: branch.node.id } }"><ArrowUpRight class="size-3.5" /> 打开板块</RouterLink>
      <ActivityEntry v-for="entry in branch.items" :key="entry.id" :item="entry" :nodes="nodes"
        :color="colors.get(branch.node.id)" :can-open="canOpen(entry)"
        :status-name="typeof entry.summary?.statusId === 'string' ? statuses.get(entry.summary.statusId) : undefined"
        @open="emit('open', entry)" @open-task="emit('openTask', $event)" />
      <ActivityTreeBranch v-for="child in branch.children" :key="child.node.id" :branch="child" :nodes="nodes"
        :colors="colors" :statuses="statuses" :can-open="canOpen" @open="emit('open', $event)" @open-task="emit('openTask', $event)" />
    </div>
  </details>
</template>

<style scoped>
.activity-branch { border: 1px solid var(--border-subtle); border-radius: 8px; background: var(--bg-surface); }
.activity-branch > summary { min-height: 36px; display: flex; align-items: center; gap: 8px; padding: 5px 9px; cursor: pointer; border-radius: 8px; }
.activity-branch > summary:hover { background: var(--bg-surface-hover); }
.activity-branch > summary::before { content: '›'; color: var(--text-muted); }
.activity-branch[open] > summary::before { transform: rotate(90deg); }
.branch-count { font-size: 11px; font-variant-numeric: tabular-nums; color: var(--text-secondary); }
.branch-body { padding: 4px 7px 8px 16px; display: grid; gap: 5px; }
</style>
