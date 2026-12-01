<script setup lang="ts">
import { computed } from 'vue'
import { progressSegments, totalNodeProgress } from './nodeProgress'

const props = defineProps<{ progress: ReturnType<typeof totalNodeProgress>; legend?: boolean }>()
const segments = computed(() => progressSegments(props.progress))
</script>

<template>
  <div class="node-meter" role="img" :aria-label="segments.map((part) => part.label + ' ' + part.count).join('，')">
    <span v-for="part in segments.filter((item) => item.count > 0)" :key="part.key"
      :style="{ flexGrow: part.count, background: part.color }" :title="part.label + ' ' + part.count" />
  </div>
  <div v-if="legend" class="node-meter-legend">
    <span v-for="part in segments" :key="part.key" :title="part.label">
      <i :style="{ background: part.color }" aria-hidden="true" />{{ part.label }} <b>{{ part.count }}</b>
    </span>
  </div>
</template>

<style scoped>
.node-meter { display: flex; gap: 2px; width: 100%; height: 5px; border-radius: 4px; background: var(--bg-surface-active); }
.node-meter span { min-width: 3px; border-radius: 4px; }
.node-meter-legend { display: flex; flex-wrap: wrap; gap: 4px 11px; margin-top: 8px; color: var(--text-secondary); font-size: 11px; }
.node-meter-legend span { display: inline-flex; align-items: center; gap: 4px; }
.node-meter-legend i { height: 5px; width: 5px; border-radius: 2px; }
.node-meter-legend b { font-variant-numeric: tabular-nums; font-weight: 600; }
</style>
