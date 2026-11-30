<script setup lang="ts">
import { computed, ref } from 'vue'
import { AlertCircle, Loader2, Network } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useKnowledgeTreeQuery,
  useTasksQuery,
  useUpdateNodeMutation,
  useWorkspaceGraphQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import KnowledgeGraphCanvas from '@/modules/graph/KnowledgeGraphCanvas.vue'
import NodeDetailDrawer from '@/modules/graph/NodeDetailDrawer.vue'
import {
  buildGraphModelFromApi,
  buildGraphModelFromTree,
  type AdapterGraphNode,
} from '@/modules/graph/semantics'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()
const workspacesQuery = useWorkspacesQuery()

const activeWorkspace = computed(() =>
  (workspacesQuery.data.value ?? []).find((w) => w.id === store.activeWorkspaceId) ?? null,
)

const workspaceId = computed(() => activeWorkspace.value?.id ?? null)
const graphQuery = useWorkspaceGraphQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const updateNode = useUpdateNodeMutation()

const canvasRef = ref<InstanceType<typeof KnowledgeGraphCanvas> | null>(null)

const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))
const nodeVersionMap = computed(() => new Map(flatNodes.value.map((row) => [row.id, row.node.version])))

const blockedNodeIds = computed(() => {
  const set = new Set<string>()
  for (const task of tasksQuery.data.value ?? []) {
    if (!task.archivedAt && !task.parentTaskId && task.isBlocked && task.nodeId) {
      set.add(task.nodeId)
    }
  }
  return set
})

const graphModel = computed(() => {
  const ws = activeWorkspace.value
  if (!ws) return null
  if (graphQuery.data.value) {
    return buildGraphModelFromApi(
      ws.id,
      ws.name,
      graphQuery.data.value.nodes,
      graphQuery.data.value.links ?? [],
    )
  }
  if (treeQuery.data.value) {
    return buildGraphModelFromTree(ws.id, ws.name, treeQuery.data.value)
  }
  return null
})

const selectedNode = computed<AdapterGraphNode | null>(() => {
  if (!graphModel.value || !store.selectedNodeId) return null
  return graphModel.value.nodes.find((n) => n.id === store.selectedNodeId && !n.isRoot) ?? null
})

const selectedEntry = computed(() =>
  store.selectedNodeId
    ? flatNodes.value.find((row) => row.id === store.selectedNodeId)
    : undefined,
)

const children = computed(
  () =>
    selectedEntry.value?.node.children ??
    graphModel.value?.nodes
      .filter((node) => node.parentId === selectedNode.value?.id)
      .map((node) => ({ id: node.id, name: node.label })) ??
    [],
)

const isLoading = computed(() => graphQuery.isLoading.value && treeQuery.isLoading.value)
const isError = computed(() => graphQuery.isError.value && treeQuery.isError.value)

async function handlePinNode(payload: { nodeId: string; x: number; y: number }) {
  const wsId = workspaceId.value
  const version = nodeVersionMap.value.get(payload.nodeId)
  if (!wsId || version === undefined || updateNode.isPending.value) return
  try {
    await updateNode.mutateAsync({
      workspaceId: wsId,
      nodeId: payload.nodeId,
      payload: { pinnedX: payload.x, pinnedY: payload.y, version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleTogglePin() {
  const wsId = workspaceId.value
  const node = selectedNode.value
  if (!wsId || !node || updateNode.isPending.value) return
  const version = nodeVersionMap.value.get(node.id)
  if (version === undefined) return
  const isPinned = typeof node.pinnedX === 'number' && typeof node.pinnedY === 'number'
  try {
    if (isPinned) {
      await updateNode.mutateAsync({
        workspaceId: wsId,
        nodeId: node.id,
        payload: { clearPin: true, version },
      })
      store.pushToast(`已取消「${node.label}」坐标固定`, 'success')
    } else {
      const pos = canvasRef.value?.getNodePosition(node.id) ?? { x: 0, y: 0 }
      await updateNode.mutateAsync({
        workspaceId: wsId,
        nodeId: node.id,
        payload: { pinnedX: pos.x, pinnedY: pos.y, version },
      })
      store.pushToast(`已固定「${node.label}」画布坐标`, 'success')
    }
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <div class="flex h-full w-full overflow-hidden">
    <div class="relative min-w-0 flex-1">
      <div
        v-if="isLoading"
        class="flex h-full items-center justify-center gap-2 text-xs text-[var(--text-muted)]"
      >
        <Loader2 class="h-4 w-4 animate-spin" />
        <span>正在加载知识图谱…</span>
      </div>

      <div
        v-else-if="isError"
        class="flex h-full items-center justify-center p-6"
      >
        <div class="max-w-sm rounded-lg border border-red-500/30 bg-[var(--bg-surface)] p-5 text-center">
          <AlertCircle class="mx-auto h-6 w-6 text-red-500" />
          <p class="mt-2 text-sm font-medium text-[var(--text-primary)]">图谱加载失败</p>
          <p class="mt-1 text-xs text-[var(--text-muted)]">
            {{ normalizeApiError(graphQuery.error.value).message }}
          </p>
          <button
            type="button"
            class="wb-button wb-primary mx-auto mt-3"
            @click="graphQuery.refetch()"
          >
            重试
          </button>
        </div>
      </div>

      <template v-else-if="graphModel">
        <KnowledgeGraphCanvas
          ref="canvasRef"
          :model="graphModel"
          :selected-node-id="store.selectedNodeId"
          :focused-node-id="store.focusedNodeId"
          :theme="store.resolvedTheme"
          :blocked-node-ids="blockedNodeIds"
          :enable-pin="true"
          @select-node="store.selectNode($event)"
          @focus-node="store.focusNode($event)"
          @pin-node="handlePinNode"
        />

        <!-- Subtle empty-tree overlay hint (root node still renders cleanly) -->
        <div
          v-if="graphModel.nodes.length <= 1"
          class="pointer-events-none absolute inset-x-0 top-14 flex justify-center px-4"
        >
          <div
            class="flex items-center gap-2 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]/95 px-3.5 py-2 text-xs text-[var(--text-secondary)] shadow-sm"
          >
            <Network class="h-3.5 w-3.5 text-[var(--accent)]" />
            <span>当前空间还没有知识板块，请点击左侧知识树 右上角的「+」新建首个板块。</span>
          </div>
        </div>
      </template>
    </div>

    <NodeDetailDrawer
      v-if="workspaceId && selectedNode"
      :workspace-id="workspaceId"
      :node="selectedNode"
      :path-label="selectedEntry?.pathLabel"
      :description="selectedEntry?.node.description"
      :children="children"
      :pin-busy="updateNode.isPending.value"
      @close="store.selectNode(null)"
      @toggle-pin="handleTogglePin"
    />
  </div>
</template>
