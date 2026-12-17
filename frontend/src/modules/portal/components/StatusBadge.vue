<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    label: string
    tone?: 'ok' | 'warn' | 'info' | 'purple' | 'neutral'
  }>(),
  {
    tone: 'ok',
  },
)

const dotColor = computed(() => {
  switch (props.tone) {
    case 'warn':
      return 'var(--p-status-warn)'
    case 'info':
      return 'var(--p-status-info)'
    case 'purple':
      return 'var(--p-status-purple)'
    case 'neutral':
      return 'var(--p-muted)'
    default:
      return 'var(--p-status-ok)'
  }
})
</script>

<template>
  <span class="portal-status-badge">
    <i class="portal-status-dot" :style="{ background: dotColor }" aria-hidden="true" />
    <span>{{ label }}</span>
  </span>
</template>

<style scoped>
.portal-status-badge {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 11px;
  letter-spacing: 0.04em;
  color: var(--p-text);
}

.portal-status-dot {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  flex-shrink: 0;
  box-shadow: 0 0 0 3px color-mix(in srgb, v-bind(dotColor) 16%, var(--p-line));
}
</style>
