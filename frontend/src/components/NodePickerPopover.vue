<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { Layers, Search } from 'lucide-vue-next'
import type { UUID } from '@/api/types'
import NodeGlyph from '@/modules/nodes/NodeGlyph.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import AnchoredPopover from './AnchoredPopover.vue'
import { menuIndex } from './choiceMenu'

const props = defineProps<{
  label: string
  nodes: readonly FlatTreeOption[]
  rootLabel?: string
  disabled?: boolean
  triggerClass?: string
}>()
const emit = defineEmits<{ select: [nodeId: UUID | null] }>()
const popover = ref<InstanceType<typeof AnchoredPopover>>()
const input = ref<HTMLInputElement>()
const results = ref<HTMLElement>()
const listId = useId()
const query = ref('')
const highlighted = ref(0)
const entries = computed(() => {
  const term = query.value.trim().toLowerCase()
  const nodes = props.nodes
    .filter((node) => node.name.toLowerCase().includes(term) || node.pathLabel.toLowerCase().includes(term))
    .map((node) => ({ id: node.id, label: node.name, node }))
  const root = { id: null, label: props.rootLabel ?? '', node: null }
  return props.rootLabel && root.label.toLowerCase().includes(term) ? [root, ...nodes] : nodes
})
const optionId = (index: number) => listId + '-option-' + index
const active = computed(() => entries.value[highlighted.value])

function start() {
  query.value = ''
  highlighted.value = 0
  if (results.value) results.value.scrollTop = 0
  input.value?.focus()
}

function updateSearch(event: Event) {
  query.value = (event.target as HTMLInputElement).value
  highlighted.value = 0
  if (results.value) results.value.scrollTop = 0
}

function select(id: UUID | null) {
  popover.value?.close(true)
  emit('select', id)
}

function keyboard(event: KeyboardEvent) {
  if (event.isComposing) return
  if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
    event.preventDefault()
    highlighted.value = menuIndex(highlighted.value, entries.value.length, event.key)
    results.value?.children[highlighted.value]?.scrollIntoView({ block: 'nearest' })
  } else if (event.key === 'Enter' && active.value) {
    event.preventDefault()
    select(active.value.id)
  }
}

defineExpose({ open: () => popover.value?.open() })
</script>

<template>
  <AnchoredPopover ref="popover" :label="label" :disabled="disabled" :width="320" :trigger-class="triggerClass" role="listbox" @opened="start">
    <template #trigger>
      <slot>{{ label }}</slot>
    </template>
    <div class="node-picker-search">
      <Search class="size-3.5 shrink-0" aria-hidden="true" />
      <input ref="input" :value="query" type="search" role="combobox" aria-autocomplete="list"
        aria-expanded="true" :aria-controls="listId" :aria-activedescendant="active ? optionId(highlighted) : undefined"
        aria-label="搜索板块" placeholder="搜索板块名称或路径…" @input="updateSearch" @keydown="keyboard" />
    </div>
    <div :id="listId" ref="results" role="listbox" :aria-label="label">
      <div v-for="(entry, index) in entries" :id="optionId(index)" :key="entry.id ?? ''" role="option"
        :aria-selected="index === highlighted" class="node-picker-option"
        :class="{ 'is-active': index === highlighted }" @pointermove="highlighted = index"
        @mousedown.prevent @click="select(entry.id)">
        <NodeGlyph v-if="entry.node" :value="entry.node.node.icon" class="size-4 shrink-0" />
        <Layers v-else class="size-4 shrink-0" aria-hidden="true" />
        <div class="min-w-0">
          <div class="truncate">{{ entry.label }}</div>
          <div v-if="entry.node?.depth" class="node-picker-path truncate">
            {{ entry.node.pathLabel.slice(0, -(entry.node.name.length + 3)) }}
          </div>
        </div>
      </div>
    </div>
    <p v-if="!entries.length" class="node-picker-empty" role="status">
      {{ query.trim() ? '未找到匹配的板块' : '没有可选板块' }}
    </p>
  </AnchoredPopover>
</template>

<style scoped>
.node-picker-search {
  position: sticky; top: -5px; z-index: 1; display: flex; align-items: center; gap: 7px;
  padding: 6px 7px; margin-bottom: 4px; border-bottom: 1px solid var(--border-subtle);
  color: var(--text-secondary); background: var(--bg-surface);
}
.node-picker-search input {
  width: 100%; min-width: 0; background: transparent; color: var(--text-primary); font-size: 13px;
}
.node-picker-search input:focus { outline: none; }
.node-picker-search:focus-within { border-color: var(--accent); }
.node-picker-option {
  display: flex; align-items: center; gap: 8px; min-height: 34px; padding: 4px 7px;
  border-radius: 5px; cursor: pointer; font-size: 13px; scroll-margin-top: 38px;
}
.node-picker-option.is-active { background: var(--accent-soft); }
.node-picker-path, .node-picker-empty { font-size: 11px; color: var(--text-muted); }
.node-picker-empty { padding: 8px; }
</style>
