<script setup lang="ts">
import { computed, inject, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { routeLocationKey } from 'vue-router'
import { Graph, type GraphData, type IElementDragEvent, type IElementEvent } from '@antv/g6'
import { Crosshair, Info, Maximize2, Minus, Pin, Plus, RotateCcw } from 'lucide-vue-next'
import StatusBadge from '@/components/StatusBadge.vue'
import GraphControlPanel, { type GraphPreferences } from './GraphControlPanel.vue'
import { createForceLayout, DEFAULT_FORCES } from './forceLayout'
import { computeRadialTreeLayout, type NodePosition } from './layout'
import { createWheelClassifier } from './wheelGesture'
import {
  computeGraphLenses, getSubtreeIds, GRAPH_SEMANTIC_DISCLAIMER, GRAPH_STATUS_META, GRAPH_STATUS_ORDER,
  type AdapterGraphNode, type KnowledgeGraphModel,
} from './semantics'

export interface GraphRenderMetrics {
  firstRenderMs: number
  nodeCount: number
  edgeCount: number
  fps: number
}

const props = withDefaults(defineProps<{
  model: KnowledgeGraphModel
  selectedNodeId?: string | null
  focusedNodeId?: string | null
  theme: 'light' | 'dark'
  showLegend?: boolean
  blockedNodeIds?: ReadonlySet<string>
  enablePin?: boolean
  pinBusy?: boolean
  showArchivedToggle?: boolean
}>(), {
  selectedNodeId: null,
  focusedNodeId: null,
  showLegend: true,
  blockedNodeIds: () => new Set<string>(),
  enablePin: false,
  pinBusy: false,
  showArchivedToggle: false,
})

const includeArchived = defineModel<boolean>('includeArchived', { default: false })

const emit = defineEmits<{
  'select-node': [id: string]
  'focus-node': [id: string | null]
  'pin-node': [position: { nodeId: string; x: number; y: number }]
  'render-metrics': [metrics: GraphRenderMetrics]
}>()

const storageKey = 'learning-os.graph.preferences.v1'
const benchmark = inject(routeLocationKey, null)?.name === 'graph-benchmark'
const defaults: GraphPreferences = {
  ...DEFAULT_FORCES, layout: 'force', trackpadMode: 'pan', showLinks: true, showRoot: true, showLabels: true,
  showLegend: props.showLegend, islands: false, bottlenecks: false, pinOnDrag: false,
  nodeScale: 1, edgeWidth: 1,
}

const clamp = (value: number, min: number, max: number) => Math.max(min, Math.min(max, value))

function loadPreferences(): GraphPreferences {
  if (!props.enablePin) return defaults
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey) ?? '{}') as Partial<GraphPreferences> | null
    if (!saved) return defaults
    const settings = { ...defaults }
    const toggles = ['showLinks', 'showRoot', 'showLabels', 'showLegend', 'islands', 'bottlenecks', 'pinOnDrag'] as const
    for (const key of toggles) {
      const value = saved[key]
      if (typeof value === 'boolean') settings[key] = value
    }
    const limits = {
      nodeScale: [0.5, 1.6], edgeWidth: [0.4, 2.5], repulsion: [0.15, 3],
      linkDistance: [45, 240], gravity: [0, 3],
    } as const
    for (const key of Object.keys(limits) as (keyof typeof limits)[]) {
      const value = saved[key]
      if (typeof value === 'number' && Number.isFinite(value)) settings[key] = clamp(value, limits[key][0], limits[key][1])
    }
    if (saved.layout === 'radial') settings.layout = 'radial'
    if (saved.trackpadMode === 'zoom') settings.trackpadMode = 'zoom'
    return settings
  } catch {
    return defaults
  }
}

const settings = ref(loadPreferences())
const containerRef = ref<HTMLDivElement | null>(null)
const hoverId = ref<string | null>(null)
const legendOpen = ref(false)
const search = ref('')
const failed = ref(false)
const zoom = ref(1)

const lens = computed(() => computeGraphLenses(props.model, props.blockedNodeIds))
const visible = computed<KnowledgeGraphModel>(() => {
  const { showRoot, showLinks } = settings.value
  const { nodes, edges, rootId } = props.model
  return {
    ...props.model,
    nodes: showRoot ? nodes : nodes.filter((node) => node.id !== rootId),
    edges: edges.filter(({ kind, source, target }) =>
      (showLinks || kind !== 'link') && (showRoot || (source !== rootId && target !== rootId)),
    ),
  }
})
const nodeLookup = computed(() => new Map(visible.value.nodes.map((node) => [node.id, node])))
const hoveredNode = computed(() => nodeLookup.value.get(hoverId.value ?? ''))
const focusedIds = computed(() =>
  props.focusedNodeId && nodeLookup.value.has(props.focusedNodeId)
    ? getSubtreeIds(props.model, props.focusedNodeId)
    : null,
)
const neighbors = computed(() => {
  const nodes = new Set<string>()
  const edges = new Set<string>()
  if (hoverId.value) {
    nodes.add(hoverId.value)
    for (const edge of visible.value.edges) {
      if (edge.source === hoverId.value || edge.target === hoverId.value) {
        nodes.add(edge.source)
        nodes.add(edge.target)
        edges.add(edge.id)
      }
    }
  }
  return { nodes, edges }
})
const query = computed(() => search.value.trim().toLocaleLowerCase())
const matches = computed(() => {
  if (!query.value) return []
  const result = visible.value.nodes.filter((node) =>
    !node.isRoot && node.label.toLocaleLowerCase().includes(query.value),
  )
  return result.sort((a, b) => Number(b.label.toLocaleLowerCase().startsWith(query.value))
    - Number(a.label.toLocaleLowerCase().startsWith(query.value)))
})
const matchIds = computed(() => new Set(matches.value.map((node) => node.id)))
const hoveredCounts = computed(() => {
  const node = hoveredNode.value
  return node ? [
    { label: '完成', count: node.doneCount },
    { label: '进行', count: node.inProgressCount },
    { label: '验收', count: node.reviewCount },
    { label: '待办', count: node.todoCount },
    { label: '待整理', count: node.backlogCount },
  ] : []
})

let graph: Graph | null = null
let observer: ResizeObserver | undefined
let simulation: ReturnType<typeof createForceLayout> | undefined
let radial = new Map<string, NodePosition>()
let drag: { id: string; origin: NodePosition; position: NodePosition; moved: boolean } | null = null
let animationFrame = 0
let fpsFrame = 0
let start = 0
let firstRenderMs = 0
let firstMetricsPending = true
let ready = false
let updating = false
let topologyDirty = true
let visualDirty = true
let positionsDirty = true
let initialFraming = true
let needsFraming = true
let lastFrame = 0
let lastDragEnd = -Infinity
let cameraRevision = 0
let reduceMotion = false
const opacity = new Map<string, number>()
const edgeOpacity = new Map<string, number>()
const paintedPositions = new Map<string, NodePosition>()
const pinned = (node: AdapterGraphNode) => Number.isFinite(node.pinnedX) && Number.isFinite(node.pinnedY)

function reflow(keepPositions: boolean, topologyChanged: boolean) {
  const model = visible.value
  if (settings.value.layout === 'force') {
    // Keep deterministic radial seeds even when the root has been removed from physics.
    simulation = createForceLayout(props.model, model, keepPositions ? simulation?.positions : undefined)
  } else {
    radial = radialPositions()
  }
  if (topologyChanged) {
    topologyDirty = true
    opacity.clear()
    edgeOpacity.clear()
  }
  positionsDirty = true
  queueFrame()
}

function radialPositions() {
  const result = computeRadialTreeLayout(props.model)
  if (!settings.value.showRoot) result.delete(props.model.rootId)
  return result
}

function positions(): ReadonlyMap<string, NodePosition> {
  return settings.value.layout === 'force' ? simulation?.positions ?? radial : radial
}

function nodeScale(node: AdapterGraphNode): number {
  return node.radius * settings.value.nodeScale * 0.64
}

function labelOpacity(node: AdapterGraphNode, emphasized: boolean): number {
  if (!settings.value.showLabels) return 0
  if (emphasized || node.depth <= 1) return 1
  const dense = visible.value.nodes.length >= 300
  const threshold = 0.37 + (dense ? 0.20 : 0) + Math.min(node.depth - 2, 5) * 0.15
  const value = clamp((zoom.value - threshold) / 0.32, 0, 1)
  return value * value * (3 - 2 * value)
}

function advanceOpacity(values: Map<string, number>, id: string, target: number, fade: boolean) {
  const before = values.get(id) ?? target
  const huge = visible.value.nodes.length >= 1000
  const next = !fade || reduceMotion || Math.abs(before - target) < (huge ? 0.09 : 0.02)
    ? target : before + (target - before) * (huge ? 0.65 : 0.35)
  values.set(id, next)
  if (next !== target) visualDirty = true
  return next
}

function graphData(fade: boolean): GraphData {
  const model = visible.value
  const current = positions()
  const dark = props.theme === 'dark'
  const hasLens = settings.value.islands || settings.value.bottlenecks
  const nodeDimming = new Map<string, number>()
  const nodes = model.nodes.map((node) => {
    const point = current.get(node.id) ?? { x: 0, y: 0 }
    const palette = GRAPH_STATUS_META[node.colorKey][props.theme]
    const isHover = hoverId.value === node.id
    const isSelected = props.selectedNodeId === node.id
    const isFocus = props.focusedNodeId === node.id
    const isMatch = matchIds.value.has(node.id)
    const isIsland = settings.value.islands && lens.value.islandNodeIds.has(node.id)
    const isBottleneck = settings.value.bottlenecks && lens.value.bottleneckNodeIds.has(node.id)
    const emphasized = isHover || isSelected || isFocus || isMatch
    let target = 1
    if (hoverId.value) target = neighbors.value.nodes.has(node.id) ? 1 : 0.17
    else if (!emphasized) {
      if (focusedIds.value && !focusedIds.value.has(node.id)) target = 0.22
      if (query.value || (hasLens && !isIsland && !isBottleneck)) target = Math.min(target, 0.25)
    }
    const alpha = advanceOpacity(opacity, node.id, target, fade)
    nodeDimming.set(node.id, alpha)
    const label = labelOpacity(node, emphasized || (hoverId.value !== null && neighbors.value.nodes.has(node.id) && node.depth > 1))
    const glow = isHover || isSelected || isFocus || isMatch
    const stroke = isBottleneck || isIsland || glow ? (dark ? '#f0f0f2' : '#232429') : palette.stroke
    return {
      id: node.id,
      style: {
        x: point.x, y: point.y, size: nodeScale(node) * 2,
        fill: palette.fill, fillOpacity: 0.86 * alpha,
        stroke, strokeOpacity: alpha, lineWidth: pinned(node) || glow || isIsland || isBottleneck ? 1.7 : 0.8,
        lineDash: isIsland ? [2, 2] : undefined,
        halo: glow, haloStroke: palette.fill, haloLineWidth: 10, haloStrokeOpacity: 0.24 * alpha,
        shadowColor: glow ? palette.fill : 'transparent', shadowBlur: glow ? 12 : 0,
        cursor: node.isRoot ? 'default' as const : 'grab' as const,
        label: label > 0.01 && alpha > 0.20,
        labelText: node.label.length > 32 ? `${node.label.slice(0, 30)}…` : node.label,
        labelPlacement: 'bottom' as const, labelOffsetY: 3, labelBackground: false,
        labelFill: dark ? '#e8e8eb' : '#232429', labelOpacity: label * alpha,
        labelFontSize: node.depth <= 1 ? 13 : 11,
        labelFontFamily: 'system-ui, sans-serif', labelFontWeight: node.depth <= 1 || glow ? 600 : 400,
      },
    }
  })
  const edges = model.edges.map((edge) => {
    const cross = edge.kind === 'link'
    const isLit = neighbors.value.edges.has(edge.id)
    const normalAlpha = Math.min(nodeDimming.get(edge.source) ?? 1, nodeDimming.get(edge.target) ?? 1)
    const emphasis = advanceOpacity(edgeOpacity, edge.id, hoverId.value ? (isLit ? 1 : 0.18) : normalAlpha, fade)
    return {
      id: edge.id, source: edge.source, target: edge.target,
      style: {
        stroke: dark ? (cross ? '#a3a5ad' : '#6c6f78') : (cross ? '#52555c' : '#858891'),
        strokeOpacity: (cross ? 0.56 : 0.42) * emphasis + (isLit ? 0.33 * emphasis : 0),
        lineWidth: settings.value.edgeWidth * (0.8 + (isLit ? 0.85 * emphasis : 0)),
        lineDash: cross ? [4, 5] : undefined,
        pointerEvents: 'none' as const,
      },
    }
  })
  return { nodes, edges }
}

function recordPositions() {
  paintedPositions.clear()
  for (const [id, { x, y }] of positions()) paintedPositions.set(id, { x, y })
}

function positionUpdates(dense: boolean) {
  const threshold = dense ? 0.15 : 0.01
  const changed = []
  for (const [id, { x, y }] of positions()) {
    const before = paintedPositions.get(id)
    if (before && Math.abs(before.x - x) < threshold && Math.abs(before.y - y) < threshold) continue
    paintedPositions.set(id, { x, y })
    changed.push({ id, style: { x, y } })
  }
  return changed
}

function queueFrame() {
  if (ready && !updating && !animationFrame) animationFrame = requestAnimationFrame(drawFrame)
}

async function frameNodes(ids: Iterable<string>, mode: 'all' | 'focus' | 'search', animate: boolean) {
  const currentGraph = graph
  const host = containerRef.value
  if (!currentGraph || !ready || !host) return
  const revision = ++cameraRevision
  const coords = positions()
  let left = Infinity, top = Infinity, right = -Infinity, bottom = -Infinity
  for (const id of ids) {
    const point = coords.get(id)
    const node = nodeLookup.value.get(id)
    if (!point || !node) continue
    const padding = nodeScale(node) + 6
    left = Math.min(left, point.x - padding)
    right = Math.max(right, point.x + padding)
    top = Math.min(top, point.y - padding)
    bottom = Math.max(bottom, point.y + padding)
  }
  if (!Number.isFinite(left)) return
  const width = host.clientWidth
  const height = host.clientHeight
  const fit = Math.min((width - 100) / (right - left), (height - 100) / (bottom - top))
  const currentZoom = currentGraph.getZoom()
  const next = mode === 'search' ? currentZoom : clamp(fit, 0.08, mode === 'focus' ? 2.1 : 1)
  const center: [number, number] = [(left + right) / 2, (top + bottom) / 2]
  const origin = currentGraph.getViewportByCanvas(center)
  if (Math.abs(next - currentZoom) > 0.001) await currentGraph.zoomTo(next, false, origin)
  if (currentGraph.destroyed || revision !== cameraRevision) return
  const [x, y] = currentGraph.getViewportByCanvas(center)
  await currentGraph.translateBy([width / 2 - x, height / 2 - y], animate && !reduceMotion ? { duration: 210 } : false)
}

function resetView() {
  needsFraming = false
  initialFraming = false
  const ids = focusedIds.value
  return frameNodes(ids ?? nodeLookup.value.keys(), ids ? 'focus' : 'all', true)
}

function locate(id: string) {
  needsFraming = false
  initialFraming = false
  void frameNodes([id], 'search', true)
}

function selectMatch(id: string) {
  locate(id)
  emit('select-node', id)
}

function sendMetrics(fps: number) {
  emit('render-metrics', {
    firstRenderMs, nodeCount: visible.value.nodes.length, edgeCount: visible.value.edges.length, fps,
  })
}

async function drawFrame(now: number) {
  animationFrame = 0
  const currentGraph = graph
  if (!currentGraph || !ready) return
  const dense = visible.value.nodes.length >= 300
  // Run fewer paints on large layouts. Physics is cheap enough to advance multiple ticks per paint.
  if (dense && !drag && !topologyDirty && simulation?.active && now - lastFrame < 31) {
    queueFrame()
    return
  }
  lastFrame = now
  updating = true
  try {
    const advance = settings.value.layout === 'force' && simulation?.active
    if (advance && simulation) {
      const settleTicks = visible.value.nodes.length >= 1000 ? 15 : 8
      const ticks = reduceMotion && !drag ? 90 : dense ? (drag ? 2 : settleTicks) : 1
      for (let i = 0; i < ticks && simulation.active; i++) {
        simulation.step(settings.value, settings.value.nodeScale * 0.64)
      }
      positionsDirty = true
    }
    const replaced = topologyDirty
    if (topologyDirty || visualDirty) {
      topologyDirty = visualDirty = positionsDirty = false
      const data = graphData(!replaced)
      if (replaced) currentGraph.setData(data)
      else {
        currentGraph.updateNodeData(data.nodes ?? [])
        currentGraph.updateEdgeData(data.edges ?? [])
      }
      recordPositions()
      await currentGraph.draw()
    } else if (positionsDirty) {
      positionsDirty = false
      const changed = positionUpdates(dense && simulation?.active === true)
      if (changed.length) {
        currentGraph.updateNodeData(changed)
        await currentGraph.draw()
      }
    }
    if (currentGraph.destroyed) return
    if (needsFraming || (advance && !simulation?.active && initialFraming)) {
      needsFraming = false
      if (!simulation?.active || settings.value.layout === 'radial') initialFraming = false
      const ids = focusedIds.value
      await frameNodes(ids ?? nodeLookup.value.keys(), ids ? 'focus' : 'all', false)
    }
    if (firstMetricsPending && !topologyDirty) {
      firstMetricsPending = false
      firstRenderMs = Math.round((performance.now() - start) * 10) / 10
      sendMetrics(0)
    }
  } catch (error) {
    if (!currentGraph.destroyed) {
      console.error('Graph draw failed', error)
      failed.value = true
      ready = false
    }
  } finally {
    updating = false
    if (topologyDirty || positionsDirty || visualDirty || needsFraming ||
      (settings.value.layout === 'force' && simulation?.active)) queueFrame()
  }
}

function getNodePosition(id: string): NodePosition | null {
  const pos = positions().get(id)
  return pos ? { x: Math.round(pos.x * 10) / 10, y: Math.round(pos.y * 10) / 10 } : null
}

function finishDrag(event?: IElementDragEvent) {
  if (!drag) return
  const { id, moved, position, origin } = drag
  drag = null
  const node = nodeLookup.value.get(id)
  const shouldPin = moved && event && props.enablePin && !props.pinBusy && node &&
    (pinned(node) || settings.value.pinOnDrag || event.shiftKey)
  if (settings.value.layout === 'force') simulation?.release()
  else radial.set(id, origin)
  if (moved) lastDragEnd = performance.now()
  if (shouldPin) {
    emit('pin-node', { nodeId: id, x: Math.round(position.x * 10) / 10, y: Math.round(position.y * 10) / 10 })
  }
  invalidate()
}

function invalidate() {
  visualDirty = true
  queueFrame()
}

async function zoomBy(ratio: number) {
  if (!graph || !ready) return
  initialFraming = needsFraming = false
  await graph.zoomTo(clamp(graph.getZoom() * ratio, 0.08, 4), false)
}

function panBy(x: number, y: number) {
  if (!graph || !ready) return
  cancelInitialFraming()
  void graph.translateBy([x, y], false)
}

function evolve() {
  if (settings.value.layout !== 'force') return
  finishDrag()
  needsFraming = initialFraming = true
  reflow(false, false)
}

function monitorBenchmark() {
  if (!benchmark) return
  let frames = 0
  let since = performance.now()
  function count(now: number) {
    frames++
    if (now - since >= 600) {
      if (ready && !firstMetricsPending) sendMetrics(Math.round(frames * 1000 / (now - since)))
      frames = 0
      since = now
    }
    fpsFrame = requestAnimationFrame(count)
  }
  fpsFrame = requestAnimationFrame(count)
}

async function mountGraph() {
  const host = containerRef.value
  if (!host) return
  failed.value = false
  ready = false
  graph?.destroy()
  const currentGraph = new Graph({
    container: host, width: Math.max(1, host.clientWidth), height: Math.max(1, host.clientHeight),
    animation: false, zoomRange: [0.08, 4], behaviors: ['drag-canvas'],
  })
  graph = currentGraph
  start = performance.now()
  reflow(false, true)

  currentGraph.on('node:click', (event: IElementEvent) => {
    const node = nodeLookup.value.get(event.target.id)
    if (node && !node.isRoot && performance.now() - lastDragEnd > 180) emit('select-node', node.id)
  })
  currentGraph.on('node:dblclick', (event: IElementEvent) => {
    const node = nodeLookup.value.get(event.target.id)
    if (node) emit('focus-node', node.isRoot ? null : node.id)
  })
  currentGraph.on('node:pointerenter', (event: IElementEvent) => {
    if (!drag) hoverId.value = event.target.id
  })
  currentGraph.on('node:pointerleave', (event: IElementEvent) => {
    if (hoverId.value === event.target.id && !drag) hoverId.value = null
  })
  currentGraph.on('node:dragstart', (event: IElementDragEvent) => {
    const node = nodeLookup.value.get(event.target.id)
    const pos = node && getNodePosition(node.id)
    if (!node || node.isRoot || !pos) return
    initialFraming = needsFraming = false
    drag = { id: node.id, origin: pos, position: { ...pos }, moved: false }
  })
  currentGraph.on('node:drag', (event: IElementDragEvent) => {
    if (!drag) return
    const position = drag.position
    position.x += event.dx / currentGraph.getZoom()
    position.y += event.dy / currentGraph.getZoom()
    drag.moved = true
    if (settings.value.layout === 'force') simulation?.drag(drag.id, position)
    else radial.set(drag.id, { ...position })
    positionsDirty = true
    queueFrame()
  })
  currentGraph.on('node:dragend', (event: IElementDragEvent) => {
    finishDrag(event)
    hoverId.value = null
  })
  currentGraph.on('canvas:dragstart', () => { initialFraming = needsFraming = false })
  currentGraph.on('aftertransform', () => {
    if (!ready || currentGraph.destroyed || graph !== currentGraph) return
    zoom.value = currentGraph.getZoom()
  })

  try {
    currentGraph.setData(graphData(false))
    recordPositions()
    topologyDirty = visualDirty = positionsDirty = false
    await currentGraph.render()
    if (currentGraph.destroyed) return
    ready = true
    needsFraming = initialFraming = true
    firstMetricsPending = true
    queueFrame()
  } catch (error) {
    if (!currentGraph.destroyed) {
      console.error('Graph initialization failed', error)
      failed.value = true
    }
  }
}

watch(settings, (value) => {
  if (props.enablePin) {
    try { localStorage.setItem(storageKey, JSON.stringify(value)) } catch { /* Settings still work in memory. */ }
  }
})
watch([() => settings.value.layout, () => settings.value.showRoot, () => settings.value.showLinks], (next, prev) => {
  finishDrag()
  if (next[0] !== prev[0]) needsFraming = initialFraming = true
  if (hoverId.value && !nodeLookup.value.has(hoverId.value)) hoverId.value = null
  reflow(next[0] === prev[0], true)
})
watch(() => props.model, (next, prev) => {
  const changed = next.rootId !== prev.rootId || next.nodes.length !== prev.nodes.length ||
    next.edges.length !== prev.edges.length || next.edges.some((edge, index) => {
      const before = prev.edges[index]
      return !before || edge.id !== before.id || edge.source !== before.source || edge.target !== before.target
    }) || next.nodes.some((node, index) => node.id !== prev.nodes[index]?.id)
  if (changed) {
    finishDrag()
    hoverId.value = null
    if (benchmark || next.rootId !== prev.rootId) {
      needsFraming = initialFraming = firstMetricsPending = true
      start = performance.now()
      search.value = ''
    }
    reflow(!benchmark && next.rootId === prev.rootId, true)
  } else {
    if (settings.value.layout === 'radial') radial = radialPositions()
    const before = new Map(prev.nodes.map((node) => [node.id, node]))
    for (const node of next.nodes) {
      const old = before.get(node.id)
      if (node.pinnedX === old?.pinnedX && node.pinnedY === old?.pinnedY) continue
      simulation?.setAnchor(node.id, pinned(node) ? { x: node.pinnedX!, y: node.pinnedY! } : null)
      simulation?.warm(0.7)
    }
    invalidate()
  }
})
watch([() => settings.value.repulsion, () => settings.value.linkDistance, () => settings.value.gravity, () => settings.value.nodeScale], () => {
  if (settings.value.layout === 'force') simulation?.warm()
  invalidate()
})
watch(() => [props.selectedNodeId, props.theme, lens.value, settings.value, zoom.value, hoverId.value, query.value], invalidate)
watch(() => props.focusedNodeId, () => {
  invalidate()
  if (ready) void resetView()
})
watch(query, (_query, _prior, cleanup) => {
  const timer = window.setTimeout(() => {
    const first = matches.value[0]
    if (first) locate(first.id)
  }, 150)
  cleanup(() => window.clearTimeout(timer))
})

defineExpose({ getNodePosition, resetView, zoomIn: () => zoomBy(1.25), zoomOut: () => zoomBy(0.8) })

const classifyWheel = createWheelClassifier()
let safariPinchZoomStart: number | null = null

interface WebKitGestureEvent extends UIEvent {
  scale: number
  clientX: number
  clientY: number
}

function viewportOrigin(clientX: number, clientY: number): [number, number] | undefined {
  const host = containerRef.value
  if (!host) return undefined
  const rect = host.getBoundingClientRect()
  return [clientX - rect.left, clientY - rect.top]
}

function handleWheel(event: WheelEvent) {
  event.preventDefault()
  cancelInitialFraming()
  if (!graph || !ready || safariPinchZoomStart !== null) return
  const action = classifyWheel(event, settings.value.trackpadMode)
  if (action.kind === 'pan') {
    void graph.translateBy([action.dx, action.dy], false)
  } else if (action.kind === 'zoom') {
    const next = clamp(graph.getZoom() * action.factor, 0.08, 4)
    void graph.zoomTo(next, false, viewportOrigin(event.clientX, event.clientY))
  }
}

function handleSafariGestureStart(event: Event) {
  event.preventDefault()
  cancelInitialFraming()
  if (graph && ready) safariPinchZoomStart = graph.getZoom()
}

function handleSafariGestureChange(event: Event) {
  event.preventDefault()
  if (!graph || !ready || safariPinchZoomStart === null) return
  const gesture = event as WebKitGestureEvent
  if (!Number.isFinite(gesture.scale) || gesture.scale <= 0) return
  const next = clamp(safariPinchZoomStart * gesture.scale, 0.08, 4)
  void graph.zoomTo(next, false, viewportOrigin(gesture.clientX, gesture.clientY))
}

function handleSafariGestureEnd(event: Event) {
  event.preventDefault()
  safariPinchZoomStart = null
}

function cancelDrag() { finishDrag() }
function cancelInitialFraming() { initialFraming = needsFraming = false }

onMounted(() => {
  reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  void mountGraph()
  window.addEventListener('blur', cancelDrag)
  monitorBenchmark()
  const host = containerRef.value
  if (host) {
    host.addEventListener('wheel', handleWheel, { passive: false })
    host.addEventListener('gesturestart', handleSafariGestureStart, { passive: false })
    host.addEventListener('gesturechange', handleSafariGestureChange, { passive: false })
    host.addEventListener('gestureend', handleSafariGestureEnd, { passive: false })
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(([entry]) => {
        if (!entry || !graph || !ready) return
        const { width, height } = entry.contentRect
        if (width > 0 && height > 0) graph.resize(Math.round(width), Math.round(height))
      })
      observer.observe(host)
    }
  }
})

onBeforeUnmount(() => {
  ready = false
  cancelAnimationFrame(animationFrame)
  cancelAnimationFrame(fpsFrame)
  observer?.disconnect()
  const host = containerRef.value
  if (host) {
    host.removeEventListener('wheel', handleWheel)
    host.removeEventListener('gesturestart', handleSafariGestureStart)
    host.removeEventListener('gesturechange', handleSafariGestureChange)
    host.removeEventListener('gestureend', handleSafariGestureEnd)
  }
  window.removeEventListener('blur', cancelDrag)
  graph?.destroy()
  graph = null
})
</script>

<template>
  <div class="graph-space" :data-theme="theme">
    <div ref="containerRef" class="graph-host" role="region" tabindex="0" aria-label="知识图谱画布"
      @pointerleave="!drag && (hoverId = null)"
      @keydown.left.prevent="panBy(40, 0)" @keydown.right.prevent="panBy(-40, 0)"
      @keydown.up.prevent="panBy(0, 40)" @keydown.down.prevent="panBy(0, -40)" />

    <div v-if="failed" class="graph-error" role="alert">
      图谱绘制失败 <button class="graph-button" type="button" @click="mountGraph">重试</button>
    </div>

    <div class="top-tools">
      <button v-if="focusedIds || selectedNodeId" type="button" class="graph-button glass"
        @click="emit('focus-node', focusedIds ? null : selectedNodeId)">
        <RotateCcw v-if="focusedIds" :size="14" /><Crosshair v-else :size="14" />
        {{ focusedIds ? '退出聚焦' : '聚焦子树' }}
      </button>
      <GraphControlPanel v-model="settings" v-model:search="search" v-model:include-archived="includeArchived"
        :matches="matches.slice(0, 8)" :match-count="matches.length" :enable-pin="enablePin"
        :show-archived-toggle="showArchivedToggle" :island-count="lens.islandNodeIds.size"
        :bottleneck-count="lens.bottleneckNodeIds.size" @locate="locate" @select="selectMatch" @evolve="evolve" />
    </div>

    <div v-if="hoveredNode" class="summary glass">
      <div class="summary-title">
        <strong>{{ hoveredNode.label }}</strong>
        <Pin v-if="pinned(hoveredNode)" :size="12" aria-label="坐标已固定" />
        <StatusBadge :color-key="hoveredNode.colorKey" compact />
      </div>
      <div class="summary-progress">
        <span>{{ hoveredNode.isRoot ? '空间汇总' : `深度 L${hoveredNode.depth}` }}</span>
        <span>{{ hoveredNode.doneCount }} / {{ hoveredNode.effectiveTaskCount }} 已完成</span>
      </div>
      <progress :value="hoveredNode.doneCount" :max="Math.max(1, hoveredNode.effectiveTaskCount)" aria-label="子树任务完成进度" />
      <div class="summary-counts">
        <span v-for="part in hoveredCounts" :key="part.label"><b>{{ part.count }}</b>{{ part.label }}</span>
      </div>
    </div>

    <div v-if="settings.showLegend" class="legend glass">
      <button class="graph-button" type="button" :aria-expanded="legendOpen" @click="legendOpen = !legendOpen">
        <Info :size="14" /> {{ legendOpen ? '收起图例' : '图例' }}
      </button>
      <div v-if="legendOpen" class="legend-body">
        <div class="legend-edges"><span>父子结构</span><span v-if="settings.showLinks">跨板块关联</span></div>
        <div class="legend-status">
          <StatusBadge v-for="key in GRAPH_STATUS_ORDER" :key="key" :color-key="key" compact />
        </div>
        <p>{{ GRAPH_SEMANTIC_DISCLAIMER }}</p>
        <p>滚轮缩放 · 单击查看详情 · 双击聚焦子树<span v-if="enablePin"> · Shift 拖拽固定</span></p>
      </div>
    </div>

    <div class="zoom-tools glass" role="group" aria-label="视图缩放">
      <button type="button" class="graph-button" aria-label="缩小图谱" title="缩小" @click="zoomBy(0.8)"><Minus :size="15" /></button>
      <button type="button" class="graph-button" aria-label="放大图谱" title="放大" @click="zoomBy(1.25)"><Plus :size="15" /></button>
      <button type="button" class="graph-button" aria-label="重置视图" title="重置视图" @click="resetView"><Maximize2 :size="14" /></button>
    </div>
  </div>
</template>

<style scoped>
.graph-space {
  position: relative;
  container-type: size;
  width: 100%;
  height: 100%;
  overflow: hidden;
  --graph-dot: rgba(22, 23, 27, 0.12);
  background: radial-gradient(ellipse at 50% 42%, rgba(255, 255, 255, 0.72), transparent 68%), var(--bg-app);
}
.graph-space[data-theme="dark"] {
  --graph-dot: rgba(240, 240, 242, 0.11);
  background: radial-gradient(ellipse at 50% 44%, rgba(255, 255, 255, 0.035), transparent 64%), var(--bg-app);
}
.graph-host { position: absolute; inset: 0; touch-action: none; background: radial-gradient(circle, var(--graph-dot) .75px, transparent 1.15px) 0 0 / 22px 22px; }
.graph-host:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.glass {
  background: color-mix(in srgb, var(--bg-surface-elevated) 88%, transparent);
  border: 1px solid var(--border-strong);
  border-radius: 12px;
  color: var(--text-primary);
  backdrop-filter: blur(14px);
  box-shadow: inset 0 1px 0 var(--rim-light), 0 12px 32px var(--shadow-elevated);
}
.top-tools { position: absolute; top: 12px; right: 12px; z-index: 3; display: flex; gap: 6px; align-items: flex-start; }
.graph-button { display: inline-flex; align-items: center; gap: 6px; justify-content: center; min-height: 30px; padding: 0 8px; font-size: 12px; color: var(--text-secondary); cursor: pointer; }
.graph-button:hover { background: var(--bg-surface-hover); color: var(--text-primary); }
.graph-button:focus-visible { outline: 2px solid var(--accent); outline-offset: -2px; }
.top-tools .graph-button { min-height: 34px; }
.summary { position: absolute; top: 12px; left: 12px; width: min(240px, calc(100% - 74px)); z-index: 2; padding: 9px 11px; pointer-events: none; font-size: 11px; }
.summary-title, .summary-progress, .summary-counts { display: flex; align-items: center; justify-content: space-between; gap: 5px; }
.summary-title strong { min-width: 0; margin-right: auto; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 13px; }
.summary-progress { margin-top: 6px; color: var(--text-muted); font-variant-numeric: tabular-nums; }
.summary progress { display: block; margin: 5px 0 6px; width: 100%; height: 4px; appearance: none; border: 0; border-radius: 4px; overflow: hidden; background: var(--bg-surface-hover); accent-color: var(--status-green); }
.summary progress::-webkit-progress-bar { background: var(--bg-surface-hover); }
.summary progress::-webkit-progress-value { background: var(--status-green); border-radius: 4px; }
.summary progress::-moz-progress-bar { background: var(--status-green); }
.summary-counts span { display: grid; text-align: center; color: var(--text-muted); }
.summary-counts b { color: var(--text-primary); font-variant-numeric: tabular-nums; }
.legend { position: absolute; left: 12px; bottom: 12px; z-index: 2; max-width: min(320px, calc(100% - 24px)); font-size: 11px; }
.legend .graph-button, .zoom-tools .graph-button { border-radius: 10px; }
.legend-body { padding: 2px 10px 9px; color: var(--text-secondary); }
.legend-body p { margin-top: 6px; }
.legend-edges, .legend-status { display: flex; gap: 5px 10px; flex-wrap: wrap; margin-top: 4px; }
.legend-edges span::before { content: ''; display: inline-block; vertical-align: middle; width: 14px; margin-right: 5px; border-top: 1px solid currentColor; }
.legend-edges span + span::before { border-top-style: dashed; }
.zoom-tools { position: absolute; right: 12px; bottom: 12px; z-index: 1; display: flex; }
.graph-error { position: absolute; top: 50%; left: 50%; translate: -50% -50%; color: var(--text-primary); }
@container (max-width: 430px) {
  .summary { top: 54px; }
}
</style>
