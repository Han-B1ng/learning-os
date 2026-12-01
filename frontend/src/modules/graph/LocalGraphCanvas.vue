<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Graph, type GraphData, type IElementEvent } from '@antv/g6'
import type { LocalGraphResponse, UUID } from '@/api/types'
import {
  buildLocalGraphModel,
  GRAPH_STATUS_META,
  type LocalGraphAdapterNode,
} from './semantics'

const props = defineProps<{
  data: LocalGraphResponse | null
  theme: 'light' | 'dark'
}>()

const emit = defineEmits<{
  navigate: [nodeId: UUID]
}>()

const containerRef = ref<HTMLDivElement | null>(null)
const hovered = ref<LocalGraphAdapterNode | null>(null)

let graphInstance: Graph | null = null
let resizeObserver: ResizeObserver | null = null
let renderGeneration = 0

const adapterModel = computed(() => (props.data ? buildLocalGraphModel(props.data) : null))
const nodeLookup = computed(() => {
  const map = new Map<string, LocalGraphAdapterNode>()
  for (const n of adapterModel.value?.nodes ?? []) {
    map.set(n.id, n)
  }
  return map
})

function buildLocalG6Data(): GraphData {
  const model = adapterModel.value
  if (!model) return { nodes: [], edges: [] }

  const isDark = props.theme === 'dark'
  const labelColor = isDark ? '#d8dde6' : '#20232a'
  const edgeColor = isDark ? '#3a3e48' : '#c9ccd3'
  const linkEdgeColor = isDark ? '#6e7687' : '#7b8599'

  // Determine 1-hop vs 2-hop distance from center for clean concentric ring layout
  const adj = new Map<string, Set<string>>()
  for (const e of model.edges) {
    if (!adj.has(e.source)) adj.set(e.source, new Set())
    if (!adj.has(e.target)) adj.set(e.target, new Set())
    adj.get(e.source)!.add(e.target)
    adj.get(e.target)!.add(e.source)
  }

  const dist = new Map<string, number>([[model.centerNodeId, 0]])
  const queue = [model.centerNodeId]
  while (queue.length) {
    const cur = queue.shift()!
    const d = dist.get(cur) ?? 0
    for (const next of adj.get(cur) ?? []) {
      if (!dist.has(next)) {
        dist.set(next, d + 1)
        queue.push(next)
      }
    }
  }

  const ring1 = model.nodes.filter((n) => !n.isCenter && (dist.get(n.id) ?? 1) === 1)
  const ring2 = model.nodes.filter((n) => !n.isCenter && (dist.get(n.id) ?? 2) >= 2)
  const coords = new Map<string, { x: number; y: number }>([[model.centerNodeId, { x: 0, y: 0 }]])

  ring1.forEach((n, idx) => {
    const angle = (idx / Math.max(ring1.length, 1)) * Math.PI * 2 - Math.PI / 2
    coords.set(n.id, { x: Math.round(Math.cos(angle) * 86), y: Math.round(Math.sin(angle) * 56) })
  })
  ring2.forEach((n, idx) => {
    const angle = (idx / Math.max(ring2.length, 1)) * Math.PI * 2 - Math.PI / 3
    coords.set(n.id, { x: Math.round(Math.cos(angle) * 144), y: Math.round(Math.sin(angle) * 96) })
  })

  const nodes: NonNullable<GraphData['nodes']> = model.nodes.map((n) => {
    const pos = coords.get(n.id) ?? { x: 0, y: 0 }
    const palette = GRAPH_STATUS_META[n.colorKey][isDark ? 'dark' : 'light']
    const displayLabel = n.label.length > 12 ? `${n.label.slice(0, 11)}…` : n.label
    return {
      id: n.id,
      style: {
        x: pos.x,
        y: pos.y,
        size: n.radius * 2,
        fill: palette.fill,
        stroke: n.isCenter ? (isDark ? '#ffffff' : '#0f172a') : palette.stroke,
        lineWidth: n.isCenter ? 2.5 : 1.5,
        cursor: n.isCenter ? 'default' : 'pointer',
        labelText: displayLabel,
        labelFill: n.isCenter ? (isDark ? '#f4f5f6' : '#111827') : labelColor,
        labelFontSize: n.isCenter ? 11 : 10,
        labelFontWeight: n.isCenter ? 600 : 400,
        labelPlacement: 'bottom',
        labelOffsetY: 4,
      },
    }
  })

  const edges = model.edges.map((e) => ({
    id: e.id,
    source: e.source,
    target: e.target,
    style: {
      stroke: e.kind === 'link' ? linkEdgeColor : edgeColor,
      lineWidth: e.kind === 'link' ? 1.25 : 1.1,
      lineDash: e.kind === 'link' ? [4, 3] : undefined,
      opacity: 0.9,
    },
  }))

  return { nodes, edges }
}

async function renderLocalGraph() {
  const container = containerRef.value
  if (!container || !adapterModel.value) return
  const gen = ++renderGeneration
  const width = Math.max(200, container.clientWidth)
  const height = Math.max(150, container.clientHeight)

  if (graphInstance && !graphInstance.destroyed) {
    graphInstance.destroy()
    graphInstance = null
  }

  const graph = new Graph({
    container,
    width,
    height,
    autoFit: 'view',
    padding: 24,
    animation: false,
    zoomRange: [0.4, 2.5],
    data: buildLocalG6Data(),
    behaviors: ['drag-canvas'],
  })

  graph.on('node:click', (event: IElementEvent) => {
    const id = event.target?.id
    if (typeof id !== 'string') return
    const node = nodeLookup.value.get(id)
    if (node && !node.isCenter) {
      emit('navigate', node.id)
    }
  })

  graph.on('node:pointerenter', (event: IElementEvent) => {
    const id = event.target?.id
    if (typeof id !== 'string') return
    hovered.value = nodeLookup.value.get(id) ?? null
  })

  graph.on('node:pointerleave', () => {
    hovered.value = null
  })

  graphInstance = graph
  await graph.render()
  if (gen !== renderGeneration && !graph.destroyed) {
    graph.destroy()
  }
}

function handleLocalWheel(event: WheelEvent) {
  // Only intercept pinch-to-zoom or Cmd/Ctrl + wheel so normal sidebar scrolling never gets trapped
  if (!(event.ctrlKey || event.metaKey)) return
  event.preventDefault()
  if (!graphInstance || graphInstance.destroyed || !containerRef.value) return
  const rect = containerRef.value.getBoundingClientRect()
  const clamped = Math.max(-120, Math.min(120, event.deltaY))
  const next = Math.max(0.4, Math.min(2.5, graphInstance.getZoom() * Math.exp(-clamped * 0.01)))
  void graphInstance.zoomTo(next, false, [event.clientX - rect.left, event.clientY - rect.top])
}

onMounted(() => {
  void renderLocalGraph()
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver((entries) => {
      const rect = entries[0]?.contentRect
      if (!rect || !graphInstance || graphInstance.destroyed) return
      if (rect.width > 10 && rect.height > 10) {
        graphInstance.setSize(Math.floor(rect.width), Math.floor(rect.height))
      }
    })
    if (containerRef.value) resizeObserver.observe(containerRef.value)
  }
  containerRef.value?.addEventListener('wheel', handleLocalWheel, { passive: false })
})

watch(containerRef, (container, previous) => {
  if (previous) {
    resizeObserver?.unobserve(previous)
    previous.removeEventListener('wheel', handleLocalWheel)
  }
  if (container) {
    resizeObserver?.observe(container)
    container.addEventListener('wheel', handleLocalWheel, { passive: false })
  }
}, { flush: 'post' })

watch(
  () => [props.data, props.theme],
  () => {
    void renderLocalGraph()
  },
  { flush: 'post' },
)

onBeforeUnmount(() => {
  renderGeneration++
  containerRef.value?.removeEventListener('wheel', handleLocalWheel)
  resizeObserver?.disconnect()
  resizeObserver = null
  if (graphInstance && !graphInstance.destroyed) {
    graphInstance.destroy()
  }
  graphInstance = null
})
</script>

<template>
  <div class="local-graph-preview relative">
    <div
      v-if="adapterModel && adapterModel.nodes.length"
      ref="containerRef"
      class="h-[168px] w-full"
      role="region"
      aria-label="局部伴随图谱画布"
    />
    <p v-else class="py-12 text-center text-xs text-[var(--text-muted)]">暂无邻接板块</p>

    <div
      v-if="hovered"
      class="pointer-events-none absolute top-2 left-2 rounded bg-[var(--bg-surface)]/95 px-2 py-1 text-[11px] border border-[var(--border-subtle)] text-[var(--text-primary)]"
    >
      <span class="font-medium">{{ hovered.label }}</span>
      <span class="ml-1.5 font-mono tabular-nums text-[var(--text-muted)]">
        {{ hovered.doneCount }}/{{ hovered.effectiveTaskCount }}
      </span>
    </div>
  </div>
</template>
