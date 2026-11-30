<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useKnowledgeTreeQuery, useTrashQuery, useViewsQuery } from '@/api/queries'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const store = useWorkbenchStore()
const nodeRoute = computed(() => route.name === 'node')
const viewRoute = computed(() => route.name === 'saved-view')
const trashRoute = computed(() => route.name === 'trash')

const tree = useKnowledgeTreeQuery(() => nodeRoute.value ? store.activeWorkspaceId : null)
const views = useViewsQuery(() => viewRoute.value ? store.activeWorkspaceId : null)
const trash = useTrashQuery(() => trashRoute.value ? store.activeWorkspaceId : null)
const node = computed(() => flattenKnowledgeTree(tree.data.value ?? []).find((row) => row.id === route.params.nodeId))
const view = computed(() => views.data.value?.find((row) => row.id === route.params.viewId))
const items = computed(() => {
  const data = trash.data.value
  return data ? [
    ...data.trashedNodes.map((row) => ({ ...row, label: row.name, kind: '板块', key: '' })),
    ...data.trashedTasks.map((row) => ({ ...row, label: row.title, kind: '任务', key: row.taskKey })),
  ].sort((a, b) => Date.parse(b.deletedAt) - Date.parse(a.deletedAt)) : []
})
const title = computed(() => node.value?.name ?? view.value?.name ?? route.meta.title)
const query = computed(() => nodeRoute.value ? tree : viewRoute.value ? views : trashRoute.value ? trash : undefined)

function openGraph() {
  if (!node.value) return
  store.selectNode(node.value.id)
  store.focusNode(node.value.id)
  void router.push('/')
}
</script>

<template>
  <section class="wb-section-view">
    <header class="wb-section-heading">
      <h1>{{ title }}</h1>
      <button v-if="node" type="button" class="wb-button" @click="openGraph">在图谱中聚焦</button>
    </header>
    <p v-if="query?.isLoading.value" role="status" class="wb-section-message">加载中…</p>
    <div v-else-if="query?.isError.value" role="alert" class="wb-section-message">
      加载失败 <button type="button" class="wb-button" @click="query.refetch()">重试</button>
    </div>
    <p v-else-if="nodeRoute && !node" class="wb-section-message">当前空间中没有此板块。</p>
    <p v-else-if="viewRoute && !view" class="wb-section-message">当前空间中没有此视图。</p>
    <p v-else-if="node?.node.description" class="wb-section-message whitespace-pre-wrap">{{ node.node.description }}</p>
    <template v-else-if="trashRoute">
      <p v-if="!items.length" class="wb-section-message">回收站为空。</p>
      <ul v-else aria-label="回收站条目">
        <li v-for="item in items" :key="`${item.kind}-${item.id}`" class="wb-section-line">
          <span class="wb-badge">{{ item.kind }}</span>
          <span v-if="item.key" class="font-mono text-xs text-[var(--text-muted)]">{{ item.key }}</span>
          <span class="flex-1 truncate">{{ item.label }}</span>
          <time class="tabular-nums text-xs text-[var(--text-muted)]" :datetime="item.deletedAt">{{ new Date(item.deletedAt).toLocaleDateString('zh-CN') }}</time>
        </li>
      </ul>
    </template>
  </section>
</template>
