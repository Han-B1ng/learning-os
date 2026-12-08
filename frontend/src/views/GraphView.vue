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
const includeArchived = ref(false)
const graphQuery = useWorkspaceGraphQuery(workspaceId, computed(() => ({ includeArchived: includeArchived.value })))
const treeQuery = useKnowledgeTreeQuery(workspaceId, computed(() => ({ includeArchived: includeArchived.value })))
const tasksQuery = useTasksQuery(workspaceId, { includeInbox: false })
const updateNode = useUpdateNodeMutation()

const pendingPin = ref<{
  workspaceId: string
  nodeId: string
  pinnedX: number | null
  pinnedY: number | null
} | null>(null)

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

const serverGraph = computed(() => {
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

const graphModel = computed(() => {
  const model = serverGraph.value
  const pin = pendingPin.value
  if (!model || !pin || pin.workspaceId !== workspaceId.value) return model
  const { nodeId, pinnedX, pinnedY } = pin
  return {
    ...model,
    nodes: model.nodes.map((node) => node.id === nodeId ? { ...node, pinnedX, pinnedY } : node),
  }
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

async function savePin(nodeId: string, position: { x: number; y: number } | null): Promise<boolean> {
  const wsId = workspaceId.value
  const version = nodeVersionMap.value.get(nodeId)
  if (!wsId || pendingPin.value) return false
  if (version === undefined) {
    store.pushToast('板块版本尚未加载，暂时无法保存坐标', 'error')
    return false
  }
  pendingPin.value = {
    workspaceId: wsId, nodeId, pinnedX: position?.x ?? null, pinnedY: position?.y ?? null,
  }
  try {
    await updateNode.mutateAsync({
      workspaceId: wsId,
      nodeId,
      payload: position ? { pinnedX: position.x, pinnedY: position.y, version } : { clearPin: true, version },
    })
    return true
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
    return false
  } finally {
    pendingPin.value = null
  }
}

function handlePinNode({ nodeId, x, y }: { nodeId: string; x: number; y: number }) {
  void savePin(nodeId, { x, y })
}

async function handleTogglePin() {
  const node = selectedNode.value
  if (!node || pendingPin.value) return
  if (Number.isFinite(node.pinnedX) && Number.isFinite(node.pinnedY)) {
    if (await savePin(node.id, null)) store.pushToast(`已取消「${node.label}」坐标固定`, 'success')
    return
  }
  const position = canvasRef.value?.getNodePosition(node.id)
  if (!position) {
    store.pushToast('节点坐标尚未就绪，请稍后再试', 'error')
    return
  }
  if (await savePin(node.id, position)) store.pushToast(`已固定「${node.label}」画布坐标`, 'success')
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
          v-model:include-archived="includeArchived"
          :model="graphModel"
          :selected-node-id="store.selectedNodeId"
          :focused-node-id="store.focusedNodeId"
          :theme="store.resolvedTheme"
          :blocked-node-ids="blockedNodeIds"
          :enable-pin="true"
          :show-archived-toggle="true"
          :pin-busy="Boolean(pendingPin)"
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
      :key="selectedNode.id"
      :workspace-id="workspaceId"
      :node="selectedNode"
      :path-label="selectedEntry?.pathLabel"
      :description="selectedEntry?.node.description"
      :children="children"
      :pin-busy="Boolean(pendingPin)"
      :focused="store.focusedNodeId === selectedNode.id"
      @focus-node="store.focusNode($event)"
      @close="store.selectNode(null)"
      @toggle-pin="handleTogglePin"
    />
  </div>
</template>
