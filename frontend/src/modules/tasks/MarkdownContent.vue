<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useRouter } from 'vue-router'
import { useTasksQuery } from '@/api/queries'
import { useWorkbenchStore } from '@/stores/workbench'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { renderMarkdown } from './markdown'

const props = defineProps<{
  text: string | null | undefined
  nodes: FlatTreeOption[]
  emptyPlaceholder?: string
  showOutline?: boolean
}>()
const emit = defineEmits<{ openTask: [id: string] }>()
const router = useRouter()
const store = useWorkbenchStore()
const prefix = useId()
const root = ref<HTMLElement>()
const tasks = useTasksQuery(
  () => /\b[A-Z][A-Z0-9]{0,11}-\d+\b/.test(props.text ?? '') ? store.activeWorkspaceId : null,
  { includeInbox: true },
)
const taskIds = computed(() => new Map(tasks.data.value?.map((task) => [task.identifier, task.id])))
const nodeIds = computed(() => {
  const result = new Map<string, string | undefined>()
  for (const node of props.nodes) {
    const key = node.name.toLowerCase()
    result.set(key, result.has(key) ? undefined : node.id)
    if (node.depth > 0) result.set(node.pathLabel.toLowerCase(), node.id)
  }
  return result
})
const rendered = computed(() => renderMarkdown(props.text ?? '', prefix,
  (name) => nodeIds.value.get(name.toLowerCase()), (name) => taskIds.value.get(name)))

function follow(event: MouseEvent) {
  if (!(event.target instanceof Element)) return
  const button = event.target.closest<HTMLButtonElement>('button[data-ref-id]')
  const id = button?.dataset.refId
  if (!id) return
  if (button.dataset.refKind === 'node') void router.push({ name: 'node', params: { nodeId: id } })
  else emit('openTask', id)
}

function jump(id: string) {
  const heading = root.value?.querySelector<HTMLElement>('#' + CSS.escape(id))
  heading?.scrollIntoView({ block: 'start' })
  if (heading) {
    heading.tabIndex = -1
    heading.focus({ preventScroll: true })
  }
}
</script>

<template>
  <div v-if="text?.trim()" class="los-markdown-wrap">
    <nav v-if="showOutline && rendered.outline.length" class="los-outline" aria-label="文档大纲">
      <button v-for="heading in rendered.outline" :key="heading.id" type="button"
        :class="{ 'is-subheading': heading.depth === 3 }" :title="heading.title"
        :aria-label="heading.title" @click="jump(heading.id)" />
    </nav>
    <div ref="root" class="los-markdown" @click.stop="follow" v-html="rendered.html" />
  </div>
  <p v-else-if="emptyPlaceholder" class="text-[var(--text-muted)]">{{ emptyPlaceholder }}</p>
</template>
