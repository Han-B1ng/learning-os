<script setup lang="ts">
import { computed } from 'vue'
import { nodeAppearance } from '@/shared/nodeAppearance'

const props = defineProps<{ value?: string | null; fallback?: string }>()
const appearance = computed(() => nodeAppearance(props.value))
</script>

<template>
  <component :is="appearance.glyph.icon" :style="{ color: appearance.color?.ink ?? fallback ?? 'var(--accent)' }" aria-hidden="true" />
</template>
