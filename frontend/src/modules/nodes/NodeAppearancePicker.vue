<script setup lang="ts">
import { ref } from 'vue'
import { nodeAppearance, nodeColors, nodeIcons } from './nodeAppearance'

const props = defineProps<{ value?: string | null; busy?: boolean }>()
const emit = defineEmits<{ save: [icon: string]; cancel: [] }>()
const initial = nodeAppearance(props.value)
const color = ref(initial.color?.key ?? nodeColors[0].key)
const glyph = ref(initial.glyph.key)
</script>

<template>
  <form class="appearance-picker" @submit.prevent="emit('save', `${color}:${glyph}`)">
    <div class="appearance-options" role="group" aria-label="板块颜色">
      <button v-for="item in nodeColors" :key="item.key" type="button" class="wb-icon"
        :aria-label="item.name" :title="item.name" :aria-pressed="color === item.key" @click="color = item.key">
        <span class="color-chip" :style="{ background: item.ink }" />
      </button>
    </div>
    <div class="appearance-options" role="group" aria-label="板块图标">
      <button v-for="item in nodeIcons" :key="item.key" class="wb-icon" type="button"
        :aria-label="item.label" :title="item.label" :aria-pressed="glyph === item.key" @click="glyph = item.key">
        <component :is="item.icon" class="size-4" />
      </button>
    </div>
    <div class="flex justify-end gap-1">
      <button type="button" class="wb-button" :disabled="busy" @click="emit('cancel')">取消</button>
      <button type="submit" class="wb-button wb-outlined" :disabled="busy">保存外观</button>
    </div>
  </form>
</template>

<style scoped>
.appearance-picker { display: grid; gap: 6px; padding: 7px; border: 1px solid var(--border-subtle); border-radius: 8px; background: var(--bg-app); }
.appearance-options { display: flex; flex-wrap: wrap; gap: 3px; }
.appearance-options button[aria-pressed='true'] { background: var(--accent-soft); outline: 1px solid var(--accent); }
.color-chip { width: 13px; height: 13px; border-radius: 4px; }
</style>
