<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowRight, BookOpen, Box, ExternalLink, Link2, ListChecks, Search } from 'lucide-vue-next'
import { searchKnowledge } from '@/api/graph'
import type { KnowledgeSearchHit, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { safeHttpUrl } from '@/shared/safeUrl'

const props = defineProps<{
  open: boolean
  workspaceId: UUID | null
  commands: { id: string; label: string; hint?: string; run: () => void }[]
}>()
const emit = defineEmits<{ close: []; selectHit: [hit: KnowledgeSearchHit] }>()

const search = ref('')
const query = computed(() => search.value.trim())
const cursor = ref(0)
const hits = ref<KnowledgeSearchHit[]>([])
const status = ref<'pending' | 'ready' | 'error'>('ready')
const hitTypes = {
  node: { label: '知识板块', icon: Box },
  task: { label: '任务笔记', icon: ListChecks },
  review: { label: '费曼复述', icon: BookOpen },
  resource: { label: '学习资料', icon: Link2 },
}
const commands = computed(() => {
  const tokens = query.value.toLowerCase().split(/\s+/)
  return props.commands.filter((command) =>
    tokens.every((token) => `${command.label} ${command.hint ?? ''}`.toLowerCase().includes(token)),
  ).slice(0, 50)
})

watch(() => props.open, () => { search.value = '' })
watch([() => props.open, () => props.workspaceId, query], ([open, workspaceId, q], _, onCleanup) => {
  cursor.value = 0
  hits.value = []
  status.value = 'ready'
  if (!open || !workspaceId || !q) return

  status.value = 'pending'
  const controller = new AbortController()
  const timer = window.setTimeout(async () => {
    try {
      const result = await searchKnowledge(workspaceId, q, controller.signal)
      if (controller.signal.aborted) return
      hits.value = result
      status.value = 'ready'
    } catch {
      if (!controller.signal.aborted) status.value = 'error'
    }
  }, 150)
  onCleanup(() => {
    window.clearTimeout(timer)
    controller.abort()
  })
})

const representedHits = computed(() => {
  if (!query.value) return []
  const pattern = new RegExp(`(${query.value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')})`, 'giu')
  return hits.value.map(hit => ({
    hit,
    preview: hit.snippet.split(pattern),
    url: hit.type === 'resource' && hit.url ? safeHttpUrl(hit.url) : undefined,
  }))
})

function move(offset: number) {
  const count = commands.value.length + hits.value.length
  if (!count) return
  cursor.value = (Math.min(cursor.value, count - 1) + offset + count) % count
  document.getElementById(`command-${cursor.value}`)?.scrollIntoView?.({ block: 'nearest' })
}

function run(index: number) {
  const command = commands.value[index]
  const hit = hits.value[index - commands.value.length]
  if (!command && !hit) return
  emit('close')
  if (command) command.run()
  else emit('selectHit', hit)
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
          class="wb-field min-w-0 flex-1"
          placeholder="搜索笔记、资料或命令…"
          aria-label="搜索知识库和命令"
          @keydown.down.prevent="move(1)"
          @keydown.up.prevent="move(-1)"
          @keydown.enter="($event as KeyboardEvent).isComposing && $event.preventDefault()"
        />
      </label>
    </form>
    <div class="palette-results mt-3 max-h-[50dvh] overflow-y-auto">
      <p v-if="!commands.length && (!query || !workspaceId)" class="px-2 py-3 text-[var(--text-muted)]">没有匹配的命令</p>
      <button
        v-for="(result, index) in commands"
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
        <span v-if="result.hint" class="palette-chip max-w-[50%] font-mono">{{ result.hint }}</span>
      </button>
      <section v-if="query && workspaceId" aria-label="知识库全文检索">
        <h2 class="px-2 pt-3 pb-1 text-xs font-medium text-[var(--text-muted)]">知识库全文检索</h2>
        <p v-if="status === 'pending'" class="palette-message" role="status">搜索中…</p>
        <p v-else-if="status === 'error'" class="palette-message" role="alert">知识库搜索失败，请稍后重试。</p>
        <p v-else-if="!hits.length" class="palette-message" role="status">没有匹配的知识库记录</p>
        <div v-for="({ hit, preview, url }, i) in representedHits" :key="`${hit.type}-${hit.id}`" class="flex items-center gap-1">
          <button
            :id="`command-${commands.length + i}`"
            type="button"
            class="wb-row min-w-0 flex-1 py-2 text-left"
            :class="{ 'is-current': commands.length + i === cursor }"
            @mouseenter="cursor = commands.length + i"
            @click="run(commands.length + i)"
          >
            <component :is="hitTypes[hit.type].icon" class="size-4 shrink-0" aria-hidden="true" />
            <span class="grid min-w-0 gap-1">
              <span class="flex min-w-0 flex-wrap items-center gap-1">
                <span class="text-xs text-[var(--text-muted)]">{{ hitTypes[hit.type].label }}</span>
                <span v-if="hit.identifier" class="font-mono text-xs text-[var(--text-muted)]">{{ hit.identifier }}</span>
                <span class="truncate font-medium">{{ hit.label }}</span>
                <span class="palette-chip max-w-full">{{ hit.nodePath }}</span>
              </span>
              <span class="line-clamp-2 break-words text-xs text-[var(--text-secondary)]">
                <template v-for="(part, j) in preview" :key="j"><mark v-if="j % 2">{{ part }}</mark><template v-else>{{ part }}</template></template>
              </span>
            </span>
          </button>
          <a v-if="url" :href="url" class="wb-icon" target="_blank" rel="noopener noreferrer" :aria-label="`在新标签打开 ${hit.label}`">
            <ExternalLink class="size-4" aria-hidden="true" />
          </a>
        </div>
      </section>
    </div>
  </BaseModal>
</template>

<style scoped>
.palette-chip {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  color: var(--text-muted);
  border-radius: 5px;
  padding: 1px 5px;
  font-size: 11px;
}
.palette-message { padding: 8px; color: var(--text-muted); }
mark { color: var(--text-primary); background: var(--accent-soft); text-decoration: underline; }
@media (width < 768px) {
  input { font-size: 16px; }
  .palette-results :is(.wb-row, .wb-icon) { min-height: 44px; }
  .palette-results .wb-icon { width: 44px; }
}
</style>
