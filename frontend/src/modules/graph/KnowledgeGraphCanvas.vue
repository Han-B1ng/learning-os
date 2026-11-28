<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Graph, type GraphData, type IElementEvent } from '@antv/g6'
import { Crosshair, Info, Maximize2, Minus, Plus, RotateCcw } from 'lucide-vue-next'
import StatusBadge from '@/components/StatusBadge.vue'
import { computeRadialTreeLayout } from './layout'
import {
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
  }>(),
  {
    selectedNodeId: null,
    focusedNodeId: null,
    showLegend: true,
  },
)

const emit = defineEmits<{
  (e: 'select-node', nodeId: string): void
  (e: 'focus-node', nodeId: string | null): void
  (e: 'render-metrics', metrics: GraphRenderMetrics): void
}>()

const containerRef = ref<HTMLDivElement | null>(null)
const hoveredNode = ref<AdapterGraphNode | null>(null)
const legendOpen = ref(true)
const firstRenderMs = ref<number>(0)
const currentFps = ref<number>(60)

let graphInstance: Graph | null = null
let resizeObserver: ResizeObserver | null = null
let fpsRafId: number | null = null
let renderGeneration = 0

const activeModel = computed<KnowledgeGraphModel>(() =>
  extractSubtreeModel(props.model, props.focusedNodeId),
)

const nodeLookup = computed(() => {
  const map = new Map<string, AdapterGraphNode>()
  for (const node of activeModel.value.nodes) {
    map.set(node.id, node)
  }
  return map
})

function buildG6Data(model: KnowledgeGraphModel): GraphData {
  const positions = computeRadialTreeLayout(model)
  const isDark = props.theme === 'dark'
  const denseGraph = model.nodes.length >= 300
  const labelColor = isDark ? '#e2e8f0' : '#1e293b'
  const edgeColor = isDark ? '#334155' : '#cbd5e1'
  const rootFill = isDark ? '#1e293b' : '#0f172a'
  const rootStroke = isDark ? '#6c8cff' : '#3b5bdb'

  const nodes = model.nodes.map((node) => {
    const pos = positions.get(node.id) ?? { x: 0, y: 0 }
    const palette = GRAPH_STATUS_META[node.colorKey][isDark ? 'dark' : 'light']
    const isSelected = props.selectedNodeId === node.id
    const showLabel =
      node.isRoot ||
      isSelected ||
      !denseGraph ||
      node.depth <= (model.nodes.length >= 1000 ? 1 : 2)

    const displayLabel =
      node.label.length > 22 ? `${node.label.slice(0, 20)}…` : node.label

    return {
      id: node.id,
      data: {
        label: node.label,
        colorKey: node.colorKey,
        isRoot: node.isRoot,
      },
      style: {
        x: pos.x,
        y: pos.y,
        size: node.radius * 2,
        fill: node.isRoot ? rootFill : palette.fill,
        stroke: isSelected ? (isDark ? '#ffffff' : '#0f172a') : node.isRoot ? rootStroke : palette.stroke,
        lineWidth: isSelected ? 3 : node.isRoot ? 2.5 : 1.5,
        cursor: 'pointer',
        labelText: showLabel
          ? node.isRoot
            ? displayLabel
            : `${GRAPH_STATUS_META[node.colorKey].symbol} ${displayLabel}`
          : '',
        labelFill: labelColor,
        labelFontSize: node.isRoot ? 13 : denseGraph ? 10 : 11,
        labelFontWeight: node.isRoot || isSelected ? 600 : 400,
        labelPlacement: 'bottom',
        labelOffsetY: 5,
        labelBackground: !denseGraph || node.isRoot || isSelected,
        labelBackgroundFill: isDark ? 'rgba(14, 16, 20, 0.78)' : 'rgba(248, 249, 251, 0.85)',
        labelBackgroundRadius: 3,
        labelPadding: [1, 4, 1, 4],
      },
    }
  })

  const edges = model.edges.map((edge) => ({
    id: edge.id,
    source: edge.source,
    target: edge.target,
    style: {
      stroke: edgeColor,
      lineWidth: denseGraph ? 0.8 : 1.25,
      opacity: denseGraph ? 0.55 : 0.85,
    },
  }))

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
    autoFit: 'view',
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
  await graphInstance.fitView()
}

async function zoomBy(ratio: number) {
  if (!graphInstance || graphInstance.destroyed) return
  const currentZoom = graphInstance.getZoom()
  await graphInstance.zoomTo(Math.max(0.1, Math.min(4, currentZoom * ratio)))
}

defineExpose({
  resetView,
  zoomIn: () => zoomBy(1.25),
  zoomOut: () => zoomBy(0.8),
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
  () => [activeModel.value, props.theme, props.selectedNodeId],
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

    <!-- Top-right Canvas Controls -->
    <div
      class="absolute top-3 right-3 z-10 flex items-center gap-1 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]/95 p-1 shadow-sm backdrop-blur-sm"
    >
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
        title="重置视图 (Fit View)"
        @click="resetView"
      >
        <Maximize2 class="h-3.5 w-3.5" />
        <span>Reset View</span>
      </button>
      <button
        v-if="focusedNodeId"
        type="button"
        class="flex h-7 items-center gap-1 rounded-md bg-[var(--accent-soft)] px-2 text-xs font-medium text-[var(--accent)] hover:opacity-90"
        title="返回全局图谱"
        @click="emit('focus-node', null)"
      >
        <RotateCcw class="h-3.5 w-3.5" />
        <span>退出 Focus</span>
      </button>
      <button
        v-else-if="selectedNodeId"
        type="button"
        class="flex h-7 items-center gap-1 rounded-md px-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="聚焦当前选中节点的子树"
        @click="emit('focus-node', selectedNodeId)"
      >
        <Crosshair class="h-3.5 w-3.5" />
        <span>Focus 子树</span>
      </button>
    </div>

    <!-- Hover Summary Card -->
    <div
      v-if="hoveredNode"
      class="pointer-events-none absolute top-3 left-3 z-20 w-72 rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)]/95 p-3 shadow-lg backdrop-blur-sm"
    >
      <div class="flex items-start justify-between gap-2">
        <div class="min-w-0">
          <div class="truncate text-sm font-semibold text-[var(--text-primary)]">
            {{ hoveredNode.label }}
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

    <!-- Bottom-left Semantic Legend & DEC-030 Disclaimer -->
    <div
      v-if="showLegend"
      class="absolute bottom-3 left-3 z-10 max-w-md rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]/92 p-2.5 text-xs shadow-sm backdrop-blur-sm"
    >
      <div class="flex items-center justify-between gap-2">
        <div class="flex items-center gap-1.5 font-medium text-[var(--text-secondary)]">
          <Info class="h-3.5 w-3.5 text-[var(--text-muted)]" />
          <span>图谱状态语义（节点尺寸 = 有效任务数非线性缩放）</span>
        </div>
        <button
          type="button"
          class="text-[11px] text-[var(--text-muted)] hover:text-[var(--text-primary)]"
          @click="legendOpen = !legendOpen"
        >
          {{ legendOpen ? '收起' : '展开' }}
        </button>
      </div>

      <div v-if="legendOpen" class="mt-2 space-y-2">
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
          交互提示：滚轮缩放 · 拖动画布平移 · 单击节点查看详情 · 双击节点 Focus 子树
        </p>
      </div>
    </div>
  </div>
</template>
