<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Graph, type GraphData, type IElementEvent } from '@antv/g6'
import { Check, Crosshair, Info, LayoutGrid, Maximize2, Minus, Pin, Plus, RotateCcw } from 'lucide-vue-next'
import StatusBadge from '@/components/StatusBadge.vue'
import { computeRadialTreeLayout } from './layout'
import {
  computeGraphLenses,
  extractSubtreeModel,
  formatCompletionRate,
  GRAPH_SEMANTIC_DISCLAIMER,
  GRAPH_STATUS_META,
  GRAPH_STATUS_ORDER,
  type AdapterGraphNode,
  type KnowledgeGraphModel,
} from './semantics'

export interface GraphRenderMetrics {
  firstRenderMs: number
  nodeCount: number
  edgeCount: number
  fps: number
}

const props = withDefaults(
  defineProps<{
    model: KnowledgeGraphModel
    selectedNodeId?: string | null
    focusedNodeId?: string | null
    theme: 'light' | 'dark'
    showLegend?: boolean
    blockedNodeIds?: ReadonlySet<string>
    enablePin?: boolean
  }>(),
  {
    selectedNodeId: null,
    focusedNodeId: null,
    showLegend: true,
    blockedNodeIds: () => new Set<string>(),
    enablePin: false,
  },
)

const emit = defineEmits<{
  (e: 'select-node', nodeId: string): void
  (e: 'focus-node', nodeId: string | null): void
  (e: 'render-metrics', metrics: GraphRenderMetrics): void
  (e: 'pin-node', payload: { nodeId: string; x: number; y: number }): void
}>()

const containerRef = ref<HTMLDivElement | null>(null)
const hoveredNode = ref<AdapterGraphNode | null>(null)
const legendOpen = ref(false)
const displayMenuOpen = ref(false)
const firstRenderMs = ref<number>(0)
const currentFps = ref<number>(60)

// Display & Lens Controls (aligned with Overlay_GraphDisplay.png)
const showNodeLabels = ref(true)
const showEdges = ref(true)
const showLegendBar = ref(props.showLegend)
const highlightIslands = ref(false)
const highlightBottlenecks = ref(false)
const lodCompact = ref(false)

let graphInstance: Graph | null = null
let resizeObserver: ResizeObserver | null = null
let fpsRafId: number | null = null
let renderGeneration = 0

const activeModel = computed<KnowledgeGraphModel>(() =>
  extractSubtreeModel(props.model, props.focusedNodeId),
)

const lensAnalysis = computed(() => computeGraphLenses(activeModel.value, props.blockedNodeIds))
const anyLensActive = computed(() => highlightIslands.value || highlightBottlenecks.value)

const nodeLookup = computed(() => {
  const map = new Map<string, AdapterGraphNode>()
  for (const node of activeModel.value.nodes) {
    map.set(node.id, node)
  }
  return map
})

function isLensMatched(nodeId: string): boolean {
  if (!anyLensActive.value) return true
  return (
    (highlightIslands.value && lensAnalysis.value.islandNodeIds.has(nodeId)) ||
    (highlightBottlenecks.value && lensAnalysis.value.bottleneckNodeIds.has(nodeId))
  )
}

function buildG6Data(model: KnowledgeGraphModel): GraphData {
  const positions = computeRadialTreeLayout(model)
  const isDark = props.theme === 'dark'
  const denseGraph = model.nodes.length >= 300
  const labelColor = isDark ? '#e2e8f0' : '#1e293b'
  const edgeColor = isDark ? '#303238' : '#c9ccd3'
  const linkEdgeColor = isDark ? '#6e7687' : '#7b8599'
  const rootFill = isDark ? '#2a2c31' : '#3a3d43'
  const rootStroke = isDark ? '#a0a8b8' : '#515c70'

  const nodes: NonNullable<GraphData['nodes']> = model.nodes.map((node) => {
    const pos = positions.get(node.id) ?? { x: 0, y: 0 }
    const palette = GRAPH_STATUS_META[node.colorKey][isDark ? 'dark' : 'light']
    const isSelected = props.selectedNodeId === node.id
    const isPinned = !node.isRoot && typeof node.pinnedX === 'number' && typeof node.pinnedY === 'number'
    const matchedLens = node.isRoot ? !anyLensActive.value : isLensMatched(node.id)
    const isBottleneck = highlightBottlenecks.value && lensAnalysis.value.bottleneckNodeIds.has(node.id)
    const isIsland = highlightIslands.value && lensAnalysis.value.islandNodeIds.has(node.id)

    const allowLabel =
      showNodeLabels.value &&
      (node.isRoot ||
        isSelected ||
        (anyLensActive.value && matchedLens) ||
        (!lodCompact.value && (!denseGraph || node.depth <= (model.nodes.length >= 1000 ? 1 : 2))))

    const displayLabel =
      node.label.length > 22 ? `${node.label.slice(0, 20)}…` : node.label

    const strokeColor = isSelected
      ? isDark
        ? '#ffffff'
        : '#0f172a'
      : isBottleneck
        ? isDark
          ? '#edc780'
          : '#d97706'
        : isIsland
          ? isDark
            ? '#85aef9'
            : '#2563eb'
          : node.isRoot
            ? rootStroke
            : palette.stroke

    return {
      id: node.id,
      data: {
        label: node.label,
        colorKey: node.colorKey,
        isRoot: node.isRoot,
        isPinned,
      },
      style: {
        x: pos.x,
        y: pos.y,
        size: node.radius * 2,
        fill: node.isRoot ? rootFill : palette.fill,
        stroke: strokeColor,
        lineWidth: isSelected || isBottleneck || isIsland ? 3 : isPinned ? 2.5 : node.isRoot ? 2.5 : 1.5,
        opacity: anyLensActive.value && !matchedLens && !isSelected ? 0.22 : 1,
        cursor: 'pointer',
        labelText: allowLabel
          ? node.isRoot
            ? displayLabel
            : `${isPinned ? '📌 ' : `${GRAPH_STATUS_META[node.colorKey].symbol} `}${displayLabel}`
          : '',
        labelFill: labelColor,
        labelFontSize: node.isRoot ? 13 : denseGraph ? 10 : 11,
        labelFontWeight: node.isRoot || isSelected || (anyLensActive.value && matchedLens) ? 600 : 400,
        labelPlacement: 'bottom',
        labelOffsetY: 5,
        labelBackground: !denseGraph || node.isRoot || isSelected,
        labelBackgroundFill: isDark ? 'rgba(14, 16, 20, 0.78)' : 'rgba(248, 249, 251, 0.85)',
        labelBackgroundRadius: 4,
        labelPadding: [1, 4, 1, 4],
      },
    }
  })

  const edges = showEdges.value
    ? model.edges
        .filter((edge) => !(edge.kind === 'link' && lodCompact.value))
        .map((edge) => {
          const isLink = edge.kind === 'link'
          const dimmed =
            anyLensActive.value && !isLensMatched(edge.source) && !isLensMatched(edge.target)
          return {
            id: edge.id,
            source: edge.source,
            target: edge.target,
            style: {
              stroke: isLink ? linkEdgeColor : edgeColor,
              lineWidth: isLink ? 1.35 : denseGraph ? 0.8 : 1.25,
              lineDash: isLink ? [5, 4] : undefined,
              opacity: dimmed ? 0.12 : denseGraph ? 0.55 : isLink ? 0.9 : 0.85,
            },
          }
        })
    : []

  return { nodes, edges }
}

function startFpsMonitor() {
  if (typeof window === 'undefined' || fpsRafId !== null) return
  let frames = 0
  let lastTick = performance.now()

  const tick = (now: number) => {
    frames++
    const elapsed = now - lastTick
    if (elapsed >= 500) {
      currentFps.value = Math.min(120, Math.round((frames * 1000) / elapsed))
      frames = 0
      lastTick = now
      emit('render-metrics', {
        firstRenderMs: firstRenderMs.value,
        nodeCount: activeModel.value.nodes.length,
        edgeCount: activeModel.value.edges.length,
        fps: currentFps.value,
      })
    }
    fpsRafId = window.requestAnimationFrame(tick)
  }

  fpsRafId = window.requestAnimationFrame(tick)
}

function stopFpsMonitor() {
  if (fpsRafId !== null && typeof window !== 'undefined') {
    window.cancelAnimationFrame(fpsRafId)
    fpsRafId = null
  }
}

async function renderGraph() {
  const container = containerRef.value
  if (!container) return

  const gen = ++renderGeneration
  const model = activeModel.value
  const width = Math.max(320, container.clientWidth)
  const height = Math.max(320, container.clientHeight)
  const data = buildG6Data(model)

  const startTime = performance.now()

  if (graphInstance && !graphInstance.destroyed) {
    graphInstance.destroy()
    graphInstance = null
  }

  const graph = new Graph({
    container,
    width,
    height,
    autoFit: { type: 'view', options: { when: 'overflow' } },
    padding: 40,
    animation: false,
    zoomRange: [0.08, 4],
    data,
    behaviors: ['drag-canvas', 'zoom-canvas', 'drag-element'],
  })

  graph.on('node:click', (event: IElementEvent) => {
    const targetId = event.target?.id
    if (typeof targetId !== 'string') return
    const node = nodeLookup.value.get(targetId)
    if (!node || node.isRoot) return
    emit('select-node', node.id)
  })

  graph.on('node:dblclick', (event: IElementEvent) => {
    const targetId = event.target?.id
    if (typeof targetId !== 'string') return
    const node = nodeLookup.value.get(targetId)
    if (!node) return
    emit('focus-node', node.isRoot ? null : node.id)
  })

  graph.on('node:pointerenter', (event: IElementEvent) => {
    const targetId = event.target?.id
    if (typeof targetId !== 'string') return
    hoveredNode.value = nodeLookup.value.get(targetId) ?? null
  })

  graph.on('node:pointerleave', () => {
    hoveredNode.value = null
  })

  if (props.enablePin) {
    graph.on('node:dragend', (event: IElementEvent) => {
      const targetId = event.target?.id
      if (typeof targetId !== 'string') return
      const node = nodeLookup.value.get(targetId)
      if (!node || node.isRoot) return
      const pos = graph.getElementPosition(targetId)
      if (Array.isArray(pos) && pos.length >= 2 && Number.isFinite(pos[0]) && Number.isFinite(pos[1])) {
        emit('pin-node', {
          nodeId: targetId,
          x: Math.round(pos[0] * 10) / 10,
          y: Math.round(pos[1] * 10) / 10,
        })
      }
    })
  }

  graph.on('aftertransform', () => {
    if (graph.destroyed || graphInstance !== graph) return
    try {
      const zoom = graph.getZoom()
      if (!Number.isFinite(zoom)) return
      const shouldCompact = zoom < 0.55
      if (shouldCompact !== lodCompact.value) {
        lodCompact.value = shouldCompact
      }
    } catch {
      // Ignore transient transform events before viewport initialization
    }
  })

  graphInstance = graph
  await graph.render()

  if (gen !== renderGeneration) return

  const elapsed = Math.round((performance.now() - startTime) * 10) / 10
  firstRenderMs.value = elapsed

  emit('render-metrics', {
    firstRenderMs: elapsed,
    nodeCount: model.nodes.length,
    edgeCount: model.edges.length,
    fps: currentFps.value,
  })
}

async function resetView() {
  if (!graphInstance || graphInstance.destroyed) return
  const graph = graphInstance
  lodCompact.value = false
  await graph.zoomTo(1, false)
  if (!graph.destroyed) await graph.fitView({ when: 'overflow' }, false)
}

async function zoomBy(ratio: number) {
  if (!graphInstance || graphInstance.destroyed) return
  const currentZoom = graphInstance.getZoom()
  const nextZoom = Math.max(0.1, Math.min(4, currentZoom * ratio))
  await graphInstance.zoomTo(nextZoom)
  lodCompact.value = nextZoom < 0.55
}

function getNodePosition(nodeId: string): { x: number; y: number } | null {
  if (graphInstance && !graphInstance.destroyed) {
    const pos = graphInstance.getElementPosition(nodeId)
    if (Array.isArray(pos) && pos.length >= 2 && Number.isFinite(pos[0]) && Number.isFinite(pos[1])) {
      return { x: Math.round(pos[0] * 10) / 10, y: Math.round(pos[1] * 10) / 10 }
    }
  }
  const fallback = computeRadialTreeLayout(activeModel.value).get(nodeId)
  return fallback ? { x: fallback.x, y: fallback.y } : null
}

defineExpose({
  resetView,
  zoomIn: () => zoomBy(1.25),
  zoomOut: () => zoomBy(0.8),
  getNodePosition,
})

onMounted(() => {
  void renderGraph()
  startFpsMonitor()

  if (containerRef.value && typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver((entries) => {
      const entry = entries[0]
      if (!entry || !graphInstance || graphInstance.destroyed) return
      const { width, height } = entry.contentRect
      if (width > 10 && height > 10) {
        graphInstance.setSize(Math.floor(width), Math.floor(height))
      }
    })
    resizeObserver.observe(containerRef.value)
  }
})

watch(
  () => [
    activeModel.value,
    props.theme,
    props.selectedNodeId,
    showNodeLabels.value,
    showEdges.value,
    highlightIslands.value,
    highlightBottlenecks.value,
    lodCompact.value,
  ],
  () => {
    void renderGraph()
  },
)

onBeforeUnmount(() => {
  renderGeneration++
  stopFpsMonitor()
  resizeObserver?.disconnect()
  resizeObserver = null
  if (graphInstance && !graphInstance.destroyed) {
    graphInstance.destroy()
  }
  graphInstance = null
})
</script>

<template>
  <div class="relative h-full w-full overflow-hidden bg-[var(--bg-app)]">
    <!-- G6 Canvas Host -->
    <div
      ref="containerRef"
      class="h-full w-full"
      role="region"
      aria-label="知识图谱画布"
    />

    <!-- Top-right Controls: Focus toggle + Display Options Overlay -->
    <div class="absolute top-4 right-4 z-10 flex items-center gap-2">
      <button
        v-if="focusedNodeId"
        type="button"
        class="wb-button wb-outlined bg-[var(--bg-surface-subtle)]"
        @click="emit('focus-node', null)"
      >
        <RotateCcw class="size-3.5" /> 退出聚焦
      </button>
      <button
        v-else-if="selectedNodeId"
        type="button"
        class="wb-button wb-outlined bg-[var(--bg-surface-subtle)]"
        @click="emit('focus-node', selectedNodeId)"
      >
        <Crosshair class="size-3.5" /> 聚焦子树
      </button>

      <div class="relative">
        <button
          type="button"
          class="wb-button wb-outlined bg-[var(--bg-surface-subtle)]"
          :aria-expanded="displayMenuOpen"
          aria-label="图谱显示选项"
          @click="displayMenuOpen = !displayMenuOpen"
        >
          <LayoutGrid class="size-3.5" /> 显示
          <span
            v-if="anyLensActive"
            class="ml-0.5 size-1.5 rounded-full bg-[var(--status-yellow)]"
            aria-hidden="true"
          />
        </button>

        <!-- Overlay_GraphDisplay.png -->
        <div
          v-if="displayMenuOpen"
          class="graph-display-menu"
          role="dialog"
          aria-label="显示选项"
        >
          <div class="px-2 py-1 text-xs font-semibold text-[var(--text-primary)]">显示选项</div>

          <button type="button" class="wb-row w-full text-xs" @click="showNodeLabels = !showNodeLabels">
            <Check class="size-3.5" :class="showNodeLabels ? 'opacity-100' : 'opacity-0'" />
            <span>节点名称</span>
          </button>
          <button type="button" class="wb-row w-full text-xs" @click="showEdges = !showEdges">
            <Check class="size-3.5" :class="showEdges ? 'opacity-100' : 'opacity-0'" />
            <span>关系线</span>
          </button>
          <button type="button" class="wb-row w-full text-xs" @click="showLegendBar = !showLegendBar">
            <Check class="size-3.5" :class="showLegendBar ? 'opacity-100' : 'opacity-0'" />
            <span>图例</span>
          </button>

          <div class="my-1.5 border-t border-[var(--border-subtle)]" />

          <label class="graph-lens-row">
            <span>孤岛节点高亮</span>
            <span class="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
              {{ lensAnalysis.islandNodeIds.size }}
            </span>
            <input
              v-model="highlightIslands"
              type="checkbox"
              role="switch"
              class="graph-switch"
              aria-label="孤岛节点高亮"
            />
          </label>

          <label class="graph-lens-row">
            <span>阻塞瓶颈高亮</span>
            <span class="font-mono text-[11px] tabular-nums text-[var(--text-muted)]">
              {{ lensAnalysis.bottleneckNodeIds.size }}
            </span>
            <input
              v-model="highlightBottlenecks"
              type="checkbox"
              role="switch"
              class="graph-switch"
              aria-label="阻塞瓶颈高亮"
            />
          </label>
        </div>
      </div>
    </div>

    <span v-if="focusedNodeId && !hoveredNode" class="absolute top-5 left-5 text-xs text-[var(--text-muted)]">聚焦视图</span>

    <!-- Bottom-right Zoom & Fit Controls -->
    <div class="absolute right-5 bottom-5 z-10 flex items-center gap-1 rounded-[12px] border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] p-1.5">
      <button
        type="button"
        class="flex h-7 w-7 items-center justify-center rounded-md text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="放大"
        aria-label="放大图谱"
        @click="zoomBy(1.25)"
      >
        <Plus class="h-3.5 w-3.5" />
      </button>
      <button
        type="button"
        class="flex h-7 w-7 items-center justify-center rounded-md text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="缩小"
        aria-label="缩小图谱"
        @click="zoomBy(0.8)"
      >
        <Minus class="h-3.5 w-3.5" />
      </button>
      <div class="mx-0.5 h-4 w-px bg-[var(--border-subtle)]" />
      <button
        type="button"
        class="flex h-7 items-center gap-1 rounded-md px-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="重置视图"
        @click="resetView"
      >
        <Maximize2 class="h-3.5 w-3.5" />
        <span>重置视图</span>
      </button>
    </div>

    <!-- Hover Summary Card -->
    <div
      v-if="hoveredNode"
      class="pointer-events-none absolute top-3 left-3 z-20 w-72 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)]/95 p-3 shadow-lg backdrop-blur-sm"
    >
      <div class="flex items-start justify-between gap-2">
        <div class="min-w-0">
          <div class="flex items-center gap-1.5 truncate text-sm font-semibold text-[var(--text-primary)]">
            <span class="truncate">{{ hoveredNode.label }}</span>
            <Pin
              v-if="typeof hoveredNode.pinnedX === 'number' && typeof hoveredNode.pinnedY === 'number'"
              class="size-3 shrink-0 text-[var(--text-muted)]"
            />
          </div>
          <div class="mt-0.5 text-[11px] text-[var(--text-muted)]">
            {{ hoveredNode.isRoot ? 'Workspace 逻辑根（全空间汇总）' : `层级深度 L${hoveredNode.depth}` }}
          </div>
        </div>
        <StatusBadge :color-key="hoveredNode.colorKey" compact />
      </div>

      <div class="mt-2.5 grid grid-cols-2 gap-2 rounded-md bg-[var(--bg-surface-subtle)] p-2 text-xs">
        <div>
          <div class="text-[11px] text-[var(--text-muted)]">子树有效主任务</div>
          <div class="tabular-nums mt-0.5 font-mono text-sm font-semibold text-[var(--text-primary)]">
            {{ hoveredNode.effectiveTaskCount }}
          </div>
        </div>
        <div>
          <div class="text-[11px] text-[var(--text-muted)]">任务完成率</div>
          <div class="tabular-nums mt-0.5 font-mono text-sm font-semibold text-[var(--text-primary)]">
            {{ formatCompletionRate(hoveredNode.completionRate) }}
          </div>
        </div>
      </div>

      <div class="mt-2 grid grid-cols-5 gap-1 text-center text-[11px] tabular-nums">
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="text-[var(--status-blue)] font-medium">{{ hoveredNode.inProgressCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">进行</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="text-[var(--status-yellow)] font-medium">{{ hoveredNode.reviewCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">验收</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="text-[var(--status-green)] font-medium">{{ hoveredNode.doneCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">完成</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="text-[var(--text-secondary)] font-medium">{{ hoveredNode.todoCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">待办</div>
        </div>
        <div class="rounded bg-[var(--bg-surface-subtle)] py-1">
          <div class="text-[var(--text-muted)] font-medium">{{ hoveredNode.backlogCount }}</div>
          <div class="text-[10px] text-[var(--text-muted)]">Backlog</div>
        </div>
      </div>

      <p class="mt-2 border-t border-[var(--border-subtle)] pt-1.5 text-[10px] leading-relaxed text-[var(--text-muted)]">
        {{ GRAPH_SEMANTIC_DISCLAIMER }}
      </p>
    </div>

    <!-- Bottom-left Edge + Status Legend -->
    <div
      v-if="showLegendBar"
      class="absolute bottom-4 left-4 z-10 max-w-md rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]/92 px-3 py-2 text-xs shadow-sm backdrop-blur-sm"
    >
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-3 text-[11px] text-[var(--text-muted)]">
          <span class="inline-flex items-center gap-1.5">
            <span class="inline-block h-px w-3.5 bg-[var(--border-strong)]" /> 父子结构
          </span>
          <span class="inline-flex items-center gap-1.5">
            <span class="inline-block h-px w-3.5 border-t border-dashed border-[var(--text-muted)]" /> 直接关联
          </span>
        </div>
        <button
          type="button"
          class="inline-flex items-center gap-1 text-[11px] text-[var(--text-muted)] hover:text-[var(--text-primary)]"
          @click="legendOpen = !legendOpen"
        >
          <Info class="h-3 w-3" />
          {{ legendOpen ? '收起' : '图例' }}
        </button>
      </div>

      <div v-if="legendOpen" class="mt-2 space-y-2 border-t border-[var(--border-subtle)] pt-2">
        <div class="flex flex-wrap items-center gap-1.5">
          <StatusBadge
            v-for="key in GRAPH_STATUS_ORDER"
            :key="key"
            :color-key="key"
            compact
          />
        </div>
        <p class="text-[11px] leading-relaxed text-[var(--text-muted)]">
          {{ GRAPH_SEMANTIC_DISCLAIMER }}
        </p>
        <p class="text-[10px] text-[var(--text-muted)]">
          滚轮缩放 · 拖动节点自动固定坐标 · 单击查看详情 · 双击聚焦子树
        </p>
      </div>
    </div>
  </div>
</template>
