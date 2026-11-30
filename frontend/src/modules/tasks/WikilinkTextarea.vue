<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { Box } from 'lucide-vue-next'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { detectWikilinkTrigger, insertWikilinkCompletion } from './wikilinks'

const props = defineProps<{
  modelValue: string
  nodes: FlatTreeOption[]
  placeholder?: string
  rows?: number
  ariaLabel?: string
}>()

const emit = defineEmits<{
  'update:modelValue': [value: string]
  save: []
  cancel: []
}>()

const textareaRef = ref<HTMLTextAreaElement | null>(null)
const trigger = ref<{ start: number; query: string } | null>(null)
const activeIndex = ref(0)

const suggestions = computed(() => {
  if (!trigger.value) return []
  const q = trigger.value.query.trim().toLowerCase()
  return props.nodes
    .filter((row) => !q || row.name.toLowerCase().includes(q) || row.pathLabel.toLowerCase().includes(q))
    .slice(0, 6)
})

function syncTrigger() {
  const el = textareaRef.value
  if (!el) {
    trigger.value = null
    return
  }
  const found = detectWikilinkTrigger(el.value, el.selectionStart ?? el.value.length)
  trigger.value = found
  activeIndex.value = 0
}

function handleInput(event: Event) {
  const target = event.target as HTMLTextAreaElement
  emit('update:modelValue', target.value)
  syncTrigger()
}

function selectSuggestion(row: FlatTreeOption) {
  const el = textareaRef.value
  if (!el || !trigger.value) return
  const cursor = el.selectionStart ?? el.value.length
  const next = insertWikilinkCompletion(el.value, trigger.value.start, cursor, row.name)
  emit('update:modelValue', next.text)
  trigger.value = null
  void nextTick(() => {
    el.focus()
    el.setSelectionRange(next.cursor, next.cursor)
  })
}

function handleKeydown(event: KeyboardEvent) {
  if (trigger.value && suggestions.value.length) {
    if (event.key === 'ArrowDown') {
      event.preventDefault()
      activeIndex.value = (activeIndex.value + 1) % suggestions.value.length
      return
    }
    if (event.key === 'ArrowUp') {
      event.preventDefault()
      activeIndex.value = (activeIndex.value - 1 + suggestions.value.length) % suggestions.value.length
      return
    }
    if (event.key === 'Enter' || event.key === 'Tab') {
      event.preventDefault()
      const picked = suggestions.value[activeIndex.value]
      if (picked) selectSuggestion(picked)
      return
    }
    if (event.key === 'Escape') {
      event.preventDefault()
      trigger.value = null
      return
    }
  }

  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    emit('save')
  } else if (event.key === 'Escape') {
    event.preventDefault()
    emit('cancel')
  }
}

defineExpose({
  focus: () => textareaRef.value?.focus(),
})
</script>

<template>
  <div class="relative">
    <textarea
      ref="textareaRef"
      :value="modelValue"
      :rows="rows ?? 4"
      :placeholder="placeholder ?? '支持 Markdown 与 [[板块名]] 双链…'"
      :aria-label="ariaLabel ?? '文本编辑器'"
      class="wb-field w-full resize-y leading-6"
      @input="handleInput"
      @click="syncTrigger"
      @keyup="syncTrigger"
      @keydown="handleKeydown"
    />
    <ul
      v-if="trigger && suggestions.length"
      role="listbox"
      aria-label="板块双链候选"
      class="wikilink-suggest"
    >
      <li v-for="(row, index) in suggestions" :key="row.id" role="option" :aria-selected="index === activeIndex">
        <button
          type="button"
          class="wb-row w-full text-left"
          :class="{ 'is-current': index === activeIndex }"
          @mousedown.prevent="selectSuggestion(row)"
        >
          <Box class="size-3.5 shrink-0 text-[var(--text-muted)]" />
          <span class="truncate">{{ row.name }}</span>
          <span class="ml-auto truncate text-[11px] text-[var(--text-muted)]">{{ row.pathLabel }}</span>
        </button>
      </li>
    </ul>
  </div>
</template>
