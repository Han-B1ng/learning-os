<script setup lang="ts">
import { computed } from 'vue'
import type { GraphColorKey } from '@/api/types'
import { GRAPH_STATUS_META } from '@/modules/graph/semantics'

const props = withDefaults(
  defineProps<{
    colorKey: GraphColorKey
    compact?: boolean
    count?: number
  }>(),
  {
    compact: false,
    count: undefined,
  },
)

const meta = computed(() => GRAPH_STATUS_META[props.colorKey])

const colorVar = computed(() => `var(--status-${props.colorKey})`)
</script>

<template>
  <span
    class="inline-flex items-center gap-1 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] font-medium text-[var(--text-secondary)]"
    :class="compact ? 'px-1.5 py-0.5 text-[11px]' : 'px-2 py-0.5 text-xs'"
    :title="meta.description"
  >
    <span
      class="inline-block text-[10px] leading-none"
      :style="{ color: colorVar }"
      aria-hidden="true"
    >
      {{ meta.symbol }}
    </span>
    <span>{{ compact ? meta.shortBadge : meta.label }}</span>
    <span
      v-if="count !== undefined"
      class="tabular-nums ml-0.5 font-mono text-[10px] text-[var(--text-muted)]"
    >
      {{ count }}
    </span>
  </span>
</template>
