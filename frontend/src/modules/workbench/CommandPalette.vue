<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowRight, Search } from 'lucide-vue-next'
import BaseModal from '@/components/BaseModal.vue'

const props = defineProps<{
  open: boolean
  commands: { id: string; label: string; hint?: string; run: () => void }[]
}>()
const emit = defineEmits<{ close: [] }>()

const search = ref('')
const cursor = ref(0)
const results = computed(() => {
  const tokens = search.value.trim().toLowerCase().split(/\s+/)
  return props.commands.filter((command) =>
    tokens.every((token) => `${command.label} ${command.hint ?? ''}`.toLowerCase().includes(token)),
  ).slice(0, 50)
})

watch(() => props.open, () => {
  search.value = ''
  cursor.value = 0
})
watch(search, () => { cursor.value = 0 })

function move(offset: number) {
  const count = results.value.length
  if (!count) return
  cursor.value = (Math.min(cursor.value, count - 1) + offset + count) % count
  document.getElementById(`command-${cursor.value}`)?.scrollIntoView({ block: 'nearest' })
}

function run(index: number) {
  const command = results.value[index]
  if (!command) return
  emit('close')
  command.run()
}
</script>

<template>
  <BaseModal :open="open" title="命令面板" class="command-palette" @close="emit('close')">
    <form @submit.prevent="run(cursor)">
      <label class="flex items-center gap-2 px-1">
        <Search class="size-4 text-[var(--text-muted)]" />
        <input
          v-model="search"
          autofocus
          class="wb-field flex-1"
          placeholder="搜索板块、页面或命令…"
          aria-label="搜索命令"
          @keydown.down.prevent="move(1)"
          @keydown.up.prevent="move(-1)"
          @keydown.enter="($event as KeyboardEvent).isComposing && $event.preventDefault()"
        />
      </label>
    </form>
    <div class="mt-3 max-h-[50vh] overflow-y-auto">
      <p v-if="!results.length" class="px-2 py-3 text-[var(--text-muted)]">没有匹配的命令</p>
      <button
        v-for="(result, index) in results"
        :id="`command-${index}`"
        :key="result.id"
        type="button"
        class="wb-row w-full text-left"
        :class="{ 'is-current': index === cursor }"
        @mouseenter="cursor = index"
        @click="run(index)"
      >
        <ArrowRight class="size-4 shrink-0" />
        <span class="min-w-0 flex-1 truncate">{{ result.label }}</span>
        <span
          v-if="result.hint"
          class="max-w-[50%] truncate rounded border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[10.5px] text-[var(--text-muted)]"
        >
          {{ result.hint }}
        </span>
      </button>
    </div>
  </BaseModal>
</template>
