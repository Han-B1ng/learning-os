<script setup lang="ts">
import { computed } from 'vue'
import { ArrowUpRight, ChevronDown, Diamond } from 'lucide-vue-next'
import { activityBody, formatActivityAction, formatActivityTime, isAiActivity, type TimelineEvent } from '@/modules/audit/auditUtils'
import MarkdownContent from '@/modules/tasks/MarkdownContent.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'

const props = defineProps<{ item: TimelineEvent; nodes: FlatTreeOption[]; color?: string; canOpen?: boolean; compact?: boolean; statusName?: string }>()
const emit = defineEmits<{ open: []; openTask: [id: string] }>()
const content = computed(() => {
  const result = formatActivityAction(props.item)
  if (result.target !== props.item.entityType) return result
  const nodeId = props.item.entityType === 'knowledge_node' ? props.item.entityId
    : props.item.summary?.targetNodeId ?? props.item.summary?.nodeId
  return { ...result, target: props.nodes.find((node) => node.id === nodeId)?.name ?? '' }
})
const body = computed(() => activityBody(props.item))
const excerpt = computed(() => body.value?.trim().split('\n').find((line) => line.trim())?.replace(/^\s{0,3}[#>*-]+\s+/, ''))
</script>

<template>
  <article class="activity-entry" :class="{ compact, 'has-comment': body !== null }">
    <div class="entry-meta">
      <Diamond class="size-3.5 shrink-0" :style="{ color: color ?? 'var(--status-gray)' }" aria-hidden="true" />
      <time :datetime="item.createdAt">{{ formatActivityTime(item.createdAt) }}</time>
      <span class="entry-actor truncate">{{ content.actorLabel }}</span>
      <span v-if="isAiActivity(item)" class="mcp-mark">via MCP</span>
    </div>
    <div class="entry-action">
      <span>{{ content.verb }}<template v-if="item.statusChanged && statusName"> · {{ statusName }}</template></span>
      <button v-if="canOpen" type="button" class="entry-link" :title="content.target || '打开详情'" @click="emit('open')">
        <span class="truncate">{{ content.target || '打开详情' }}</span><ArrowUpRight class="size-3.5 shrink-0" />
      </button>
      <span v-else-if="content.target" class="truncate">{{ content.target }}</span>
    </div>
    <details v-if="body !== null" class="entry-comment">
      <summary>
        <ChevronDown class="size-3.5 shrink-0" />
        <span class="truncate">{{ excerpt || '展开学习进展' }}</span>
      </summary>
      <MarkdownContent class="comment-content" :text="body" :nodes="nodes" @open-task="emit('openTask', $event)" />
    </details>
  </article>
</template>

<style scoped>
.activity-entry { display: grid; grid-template-columns: minmax(135px, 220px) minmax(0, 1fr); gap: 4px 12px; padding: 7px 9px; border-radius: 6px; }
.activity-entry:hover { background: var(--bg-surface-hover); }
.entry-meta, .entry-action, .entry-link, summary { display: flex; align-items: center; min-width: 0; gap: 6px; }
.entry-meta { color: var(--text-secondary); font-size: 12px; }
.entry-meta time { font-variant-numeric: tabular-nums; color: var(--text-muted); }
.entry-action { flex-wrap: wrap; }
.entry-action > span:first-child { color: var(--text-secondary); font-size: 12px; }
.entry-link { padding: 3px 5px; border-radius: 6px; text-align: left; color: var(--text-primary); font-weight: 550; }
.entry-link:hover { background: var(--accent-soft); }
.mcp-mark { border-radius: 4px; background: var(--accent-soft); padding: 1px 5px; color: var(--text-primary); font-size: 10px; flex-shrink: 0; }
.has-comment { background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: 8px; }
.entry-comment { grid-column: 2; min-width: 0; }
.entry-comment summary { list-style: none; cursor: pointer; color: var(--text-primary); padding-block: 3px; }
.entry-comment summary::-webkit-details-marker { display: none; }
.entry-comment:not([open]) summary svg { transform: rotate(-90deg); }
.entry-comment[open] summary { border-bottom: 1px solid var(--border-subtle); padding-bottom: 5px; }
.comment-content { padding: 5px 1px; overflow-wrap: anywhere; }
.compact { grid-template-columns: minmax(0, 1fr); background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: 8px; }
.compact .entry-comment { grid-column: 1; }
@media (max-width: 900px) {
  .activity-entry { grid-template-columns: minmax(0, 1fr); }
  .entry-comment { grid-column: 1; }
}
</style>
