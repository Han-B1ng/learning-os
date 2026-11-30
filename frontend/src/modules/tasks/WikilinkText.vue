<script setup lang="ts">
import { computed } from 'vue'
import { Link2 } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { parseWikilinkSegments } from './wikilinks'

const props = defineProps<{
  text: string | null | undefined
  nodes: FlatTreeOption[]
  emptyPlaceholder?: string
}>()

const router = useRouter()

const nodeByName = computed(() => {
  const map = new Map<string, FlatTreeOption>()
  for (const row of props.nodes) {
    if (!map.has(row.name.toLowerCase())) {
      map.set(row.name.toLowerCase(), row)
    }
  }
  return map
})

const segments = computed(() => parseWikilinkSegments(props.text))

function openNode(name: string) {
  const target = nodeByName.value.get(name.toLowerCase())
  if (target) {
    void router.push({ name: 'node', params: { nodeId: target.id } })
  }
}
</script>

<template>
  <div v-if="segments.length" class="whitespace-pre-wrap break-words leading-6 text-[var(--text-secondary)]">
    <template v-for="(seg, idx) in segments" :key="idx">
      <span v-if="seg.type === 'text'">{{ seg.value }}</span>
      <button
        v-else-if="nodeByName.has(seg.name.toLowerCase())"
        type="button"
        class="wikilink-pill"
        :title="`跳转到板块：${seg.name}`"
        @click.stop="openNode(seg.name)"
      >
        <Link2 class="size-3 shrink-0" />
        <span>[[{{ seg.name }}]]</span>
      </button>
      <span v-else class="wikilink-pill is-unresolved" title="当前空间未找到同名板块">
        [[{{ seg.name }}]]
      </span>
    </template>
  </div>
  <p v-else-if="emptyPlaceholder" class="text-[var(--text-muted)]">{{ emptyPlaceholder }}</p>
</template>
