<script setup lang="ts">
import { X } from 'lucide-vue-next'

defineProps<{ removeLabel: string }>()
const emit = defineEmits<{ remove: [] }>()
</script>

<template>
  <span class="removable-chip">
    <slot />
    <button type="button" class="removable-chip-action" :aria-label="removeLabel" @click="emit('remove')">
      <X class="size-3" aria-hidden="true" />
    </button>
  </span>
</template>

<style scoped>
.removable-chip {
  display: inline-flex; align-items: center; min-width: 0; max-width: 100%;
  border: 1px solid var(--border-subtle); border-radius: 5px; background: var(--bg-surface-subtle);
}
.removable-chip :slotted(a) {
  display: inline-flex; align-items: center; gap: 4px; min-width: 0; padding: 2px 4px 2px 6px;
  font-size: 12px; color: var(--text-primary);
}
.removable-chip-action {
  display: grid; place-items: center; flex: 0 0 22px; min-height: 22px; border-radius: 4px;
  color: var(--text-muted); transition: opacity 120ms;
}
.removable-chip-action:hover {
  background: var(--bg-surface-hover); color: var(--text-primary);
}
@media (hover: hover) and (pointer: fine) {
  .removable-chip-action { opacity: 0; }
  .removable-chip:hover .removable-chip-action,
  .removable-chip:focus-within .removable-chip-action { opacity: 1; }
}
@media (any-pointer: coarse) {
  .removable-chip-action { opacity: 1; }
}
</style>
