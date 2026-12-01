import type {
  GraphColorKey,
  GraphLinkResponse,
  GraphNodeResponse,
  KnowledgeTreeNodeResponse,
  LocalGraphResponse,
} from '@/api/types'

export const GRAPH_SEMANTIC_DISCLAIMER =
  '任务完成率仅反映已记录任务的执行情况，不代表知识掌握度；包含未决定 Backlog 任务的板块不会显示为绿色。'

export interface GraphStatusVisual {
  key: GraphColorKey
  label: string
  shortBadge: string
  symbol: string
  description: string
  light: {
    fill: string
    stroke: string
    badgeBg: string
    badgeText: string
  }
  dark: {
    fill: string
    stroke: string
    badgeBg: string
    badgeText: string
  }
}

export const GRAPH_STATUS_META: Record<GraphColorKey, GraphStatusVisual> = {
  blue: {
    key: 'blue',
    label: '进行中',
    shortBadge: '进行中',
    symbol: '●',
    description: '子树内存在至少 1 个进行中（In Progress）任务',
    light: {
      fill: '#3b82f6',
      stroke: '#1d4ed8',
      badgeBg: '#dbeafe',
      badgeText: '#1e40af',
    },
    dark: {
      fill: '#60a5fa',
      stroke: '#93c5fd',
      badgeBg: '#1e3a5f',
      badgeText: '#bfdbfe',
    },
  },
  yellow: {
    key: 'yellow',
    label: '待验收',
    shortBadge: '待验收',
    symbol: '◐',
    description: '无进行中任务，子树内存在待验收（Review）任务',
    light: {
      fill: '#f59e0b',
      stroke: '#b45309',
      badgeBg: '#fef3c7',
      badgeText: '#92400e',
    },
    dark: {
      fill: '#fbbf24',
      stroke: '#fde68a',
      badgeBg: '#453013',
      badgeText: '#fde68a',
    },
  },
  green: {
    key: 'green',
    label: '全部完成',
    shortBadge: '已完成',
    symbol: '✓',
    description: '子树有效任务非空且全部完成（含 Backlog 时不会显示为绿色）',
    light: {
      fill: '#22c55e',
      stroke: '#15803d',
      badgeBg: '#dcfce7',
      badgeText: '#166534',
    },
    dark: {
      fill: '#4ade80',
      stroke: '#86efac',
      badgeBg: '#153b25',
      badgeText: '#bbf7d0',
    },
  },
  purple: {
    key: 'purple',
    label: '部分完成',
    shortBadge: '部分完成',
    symbol: '◑',
    description: '无进行中或待验收任务，且已有部分有效任务完成',
    light: {
      fill: '#8b5cf6',
      stroke: '#6d28d9',
      badgeBg: '#ede9fe',
      badgeText: '#5b21b6',
    },
    dark: {
      fill: '#a78bfa',
      stroke: '#c4b5fd',
      badgeBg: '#2e1f54',
      badgeText: '#ddd6fe',
    },
  },
  gray: {
    key: 'gray',
    label: '未开始 / 空',
    shortBadge: '未开始',
    symbol: '○',
    description: '子树内尚无有效任务，或尚未有任务进入执行/完成',
    light: {
      fill: '#94a3b8',
      stroke: '#475569',
      badgeBg: '#f1f5f9',
      badgeText: '#334155',
    },
    dark: {
      fill: '#64748b',
      stroke: '#94a3b8',
      badgeBg: '#252b38',
      badgeText: '#cbd5e1',
    },
  },
}

export const GRAPH_STATUS_ORDER: GraphColorKey[] = ['blue', 'yellow', 'green', 'purple', 'gray']

export interface TaskStatusCounts {
  effectiveTaskCount: number
  doneCount: number
  inProgressCount: number
  reviewCount: number
  todoCount?: number
  backlogCount?: number
}

/**
 * Derive default graph node color key strictly following DEC-012 & DEC-030:
 * 1. blue   — any inProgressCount > 0
 * 2. yellow — no inProgress, any reviewCount > 0
 * 3. green  — no inProgress/review, effectiveTaskCount > 0 && doneCount === effectiveTaskCount
 *             (note: backlogCount is included in effectiveTaskCount, so nodes with backlog cannot be green)
 * 4. purple — no inProgress/review, doneCount > 0 (partial completion)
 * 5. gray   — empty or not started
 */
export function deriveDefaultColorKey(counts: TaskStatusCounts): GraphColorKey {
  const effective = Math.max(0, Math.floor(counts.effectiveTaskCount))
  const inProgress = Math.max(0, Math.floor(counts.inProgressCount))
  const review = Math.max(0, Math.floor(counts.reviewCount))
  const done = Math.max(0, Math.floor(counts.doneCount))

  if (inProgress > 0) return 'blue'
  if (review > 0) return 'yellow'
  if (effective > 0 && done >= effective) return 'green'
  if (effective > 0 && done > 0) return 'purple'
  return 'gray'
}

export const NODE_RADIUS_MIN = 11
export const NODE_RADIUS_MAX = 32
export const ROOT_NODE_RADIUS = 24

/**
 * Nonlinear node radius scaling by effective task count (logarithmic growth with clamping).
 * Returns diameter-friendly radius in pixels:
 * - 0 tasks -> 11px
 * - 1 task  -> ~13.8px
 * - 5 tasks -> ~18.2px
 * - 20 tasks -> ~23.2px
 * - 100+ tasks -> capped at 32px
 */
export function computeNodeRadius(effectiveTaskCount: number): number {
  const safeCount = Number.isFinite(effectiveTaskCount) ? Math.max(0, effectiveTaskCount) : 0
  if (safeCount === 0) return NODE_RADIUS_MIN
  const scaled = NODE_RADIUS_MIN + 4 * Math.log1p(safeCount)
  return Math.round(Math.min(NODE_RADIUS_MAX, scaled) * 10) / 10
}

export function formatCompletionRate(rate: number | null | undefined): string {
  if (rate === null || rate === undefined || !Number.isFinite(rate)) {
    return '—'
  }
  return `${Math.round(rate * 100)}%`
}

// ---------------------------------------------------------------------------
// Engine-agnostic Knowledge Graph Adapter Model (per ARCHITECTURE-FRONTEND)
// ---------------------------------------------------------------------------

export interface AdapterGraphNode {
  id: string
  parentId: string | null
  label: string
  isRoot: boolean
  depth: number
  effectiveTaskCount: number
  doneCount: number
  inProgressCount: number
  reviewCount: number
  todoCount: number
  backlogCount: number
  completionRate: number | null
  colorKey: GraphColorKey
  radius: number
  pinnedX?: number | null
  pinnedY?: number | null
}

export interface AdapterGraphEdge {
  id: string
  source: string
  target: string
  kind: 'hierarchy' | 'link'
}

export interface KnowledgeGraphModel {
  rootId: string
  workspaceName: string
  nodes: AdapterGraphNode[]
  edges: AdapterGraphEdge[]
}

/**
 * Build an engine-agnostic KnowledgeGraphModel from backend WorkspaceGraphResponse nodes.
 * Creates the logical Workspace root node (not persisted in DB per DEC-030) and connects
 * top-level knowledge nodes to it with solid hierarchy edges.
 */
export function buildGraphModelFromApi(
  workspaceId: string,
  workspaceName: string,
  apiNodes: GraphNodeResponse[],
  apiLinks: GraphLinkResponse[] = [],
): KnowledgeGraphModel {
  const rootId = `workspace-root:${workspaceId}`
  const nodeById = new Map<string, GraphNodeResponse>()
  for (const n of apiNodes) {
    nodeById.set(n.id, n)
  }

  // Compute depth safely with visited guard
  const depthCache = new Map<string, number>()
  const resolveDepth = (id: string, stack = new Set<string>()): number => {
    const cached = depthCache.get(id)
    if (cached !== undefined) return cached
    const node = nodeById.get(id)
    if (!node || !node.parentId || !nodeById.has(node.parentId) || stack.has(id)) {
      depthCache.set(id, 1)
      return 1
    }
    stack.add(id)
    const d = resolveDepth(node.parentId, stack) + 1
    depthCache.set(id, d)
    return d
  }

  // Aggregate workspace-level summary for logical root node
  let rootEffective = 0
  let rootDone = 0
  let rootInProgress = 0
  let rootReview = 0
  let rootTodo = 0
  let rootBacklog = 0

  for (const n of apiNodes) {
    if (!n.parentId || !nodeById.has(n.parentId)) {
      rootEffective += n.effectiveTaskCount
      rootDone += n.doneCount
      rootInProgress += n.inProgressCount
      rootReview += n.reviewCount
      rootTodo += n.todoCount
      rootBacklog += n.backlogCount
    }
  }

  const rootColorKey = deriveDefaultColorKey({
    effectiveTaskCount: rootEffective,
    doneCount: rootDone,
    inProgressCount: rootInProgress,
    reviewCount: rootReview,
    todoCount: rootTodo,
    backlogCount: rootBacklog,
  })

  const rootNode: AdapterGraphNode = {
    id: rootId,
    parentId: null,
    label: workspaceName || 'Me',
    isRoot: true,
    depth: 0,
    effectiveTaskCount: rootEffective,
    doneCount: rootDone,
    inProgressCount: rootInProgress,
    reviewCount: rootReview,
    todoCount: rootTodo,
    backlogCount: rootBacklog,
    completionRate: rootEffective > 0 ? rootDone / rootEffective : null,
    colorKey: rootColorKey,
    radius: ROOT_NODE_RADIUS,
  }

  const sorted = [...apiNodes].sort((a, b) => a.sort - b.sort || a.name.localeCompare(b.name))
  const nodes: AdapterGraphNode[] = [rootNode]
  const edges: AdapterGraphEdge[] = []

  for (const n of sorted) {
    const parentId = n.parentId && nodeById.has(n.parentId) ? n.parentId : rootId
    const depth = resolveDepth(n.id)
    nodes.push({
      id: n.id,
      parentId,
      label: n.name,
      isRoot: false,
      depth,
      effectiveTaskCount: n.effectiveTaskCount,
      doneCount: n.doneCount,
      inProgressCount: n.inProgressCount,
      reviewCount: n.reviewCount,
      todoCount: n.todoCount,
      backlogCount: n.backlogCount,
      completionRate: n.completionRate ?? (n.effectiveTaskCount > 0 ? n.doneCount / n.effectiveTaskCount : null),
      colorKey: n.defaultColorKey,
      radius: computeNodeRadius(n.effectiveTaskCount),
      pinnedX: n.pinnedX ?? null,
      pinnedY: n.pinnedY ?? null,
    })
    edges.push({
      id: `${parentId}->${n.id}`,
      source: parentId,
      target: n.id,
      kind: 'hierarchy',
    })
  }

  const seenLinks = new Set<string>()
  for (const link of apiLinks) {
    if (!nodeById.has(link.sourceNodeId) || !nodeById.has(link.targetNodeId)) continue
    if (link.sourceNodeId === link.targetNodeId) continue
    const pairKey = [link.sourceNodeId, link.targetNodeId].sort().join('::')
    if (seenLinks.has(pairKey)) continue
    seenLinks.add(pairKey)
    edges.push({
      id: `link:${link.id}`,
      source: link.sourceNodeId,
      target: link.targetNodeId,
      kind: 'link',
    })
  }

  return {
    rootId,
    workspaceName: workspaceName || 'Me',
    nodes,
    edges,
  }
}

/**
 * Fallback builder from KnowledgeTreeNodeResponse[] when graph stats endpoint is unavailable.
 */
export function buildGraphModelFromTree(
  workspaceId: string,
  workspaceName: string,
  tree: KnowledgeTreeNodeResponse[],
): KnowledgeGraphModel {
  const flat: GraphNodeResponse[] = []
  const walk = (items: KnowledgeTreeNodeResponse[]) => {
    for (const item of items) {
      flat.push({
        id: item.id,
        parentId: item.parentId ?? null,
        name: item.name,
        icon: item.icon ?? null,
        isFavorite: item.isFavorite,
        pinnedX: item.pinnedX,
        pinnedY: item.pinnedY,
        sort: item.sort,
        effectiveTaskCount: 0,
        doneCount: 0,
        inProgressCount: 0,
        reviewCount: 0,
        todoCount: 0,
        backlogCount: 0,
        completionRate: null,
        defaultColorKey: 'gray',
      })
      if (item.children?.length) {
        walk(item.children)
      }
    }
  }
  walk(tree)
  return buildGraphModelFromApi(workspaceId, workspaceName, flat)
}

/**
 * Filter a KnowledgeGraphModel to a focused subtree (the focused node + all its descendants).
 */
export function extractSubtreeModel(
  model: KnowledgeGraphModel,
  focusNodeId: string | null,
): KnowledgeGraphModel {
  if (!focusNodeId || focusNodeId === model.rootId) {
    return model
  }
  const childrenMap = new Map<string, string[]>()
  for (const edge of model.edges) {
    if (edge.kind !== 'hierarchy') continue
    const list = childrenMap.get(edge.source)
    if (list) list.push(edge.target)
    else childrenMap.set(edge.source, [edge.target])
  }

  const included = new Set<string>()
  const queue = [focusNodeId]
  while (queue.length > 0) {
    const current = queue.shift()!
    if (included.has(current)) continue
    included.add(current)
    const kids = childrenMap.get(current)
    if (kids) {
      for (const k of kids) queue.push(k)
    }
  }

  if (!included.has(focusNodeId)) return model

  // Include direct cross-node linked neighbors of the focused node for context
  for (const edge of model.edges) {
    if (edge.kind !== 'link') continue
    if (edge.source === focusNodeId) included.add(edge.target)
    else if (edge.target === focusNodeId) included.add(edge.source)
  }

  return {
    rootId: focusNodeId,
    workspaceName: model.workspaceName,
    nodes: model.nodes.filter((n) => included.has(n.id)),
    edges: model.edges.filter((e) => included.has(e.source) && included.has(e.target)),
  }
}

export interface GraphLensAnalysis {
  islandNodeIds: Set<string>
  bottleneckNodeIds: Set<string>
}

/**
 * Compute lens highlights for the global knowledge graph:
 * - islandNodeIds: non-root nodes with no child nodes and no cross-node links
 * - bottleneckNodeIds: non-root nodes with reviewCount > 0 or containing blocked tasks
 */
export function computeGraphLenses(
  model: KnowledgeGraphModel,
  blockedNodeIds: ReadonlySet<string> = new Set(),
): GraphLensAnalysis {
  const hasChildren = new Set<string>()
  const hasExternalLink = new Set<string>()

  for (const edge of model.edges) {
    if (edge.kind === 'hierarchy') {
      hasChildren.add(edge.source)
    } else if (edge.kind === 'link') {
      hasExternalLink.add(edge.source)
      hasExternalLink.add(edge.target)
    }
  }

  const islandNodeIds = new Set<string>()
  const bottleneckNodeIds = new Set<string>()

  for (const node of model.nodes) {
    if (node.isRoot) continue
    if (!hasChildren.has(node.id) && !hasExternalLink.has(node.id)) {
      islandNodeIds.add(node.id)
    }
    if (node.reviewCount > 0 || blockedNodeIds.has(node.id)) {
      bottleneckNodeIds.add(node.id)
    }
  }

  return { islandNodeIds, bottleneckNodeIds }
}

export interface LocalGraphAdapterNode {
  id: string
  label: string
  isCenter: boolean
  colorKey: GraphColorKey
  effectiveTaskCount: number
  doneCount: number
  radius: number
}

export interface LocalGraphAdapterModel {
  centerNodeId: string
  depth: number
  nodes: LocalGraphAdapterNode[]
  edges: AdapterGraphEdge[]
}

/**
 * Adapt GET /nodes/{nodeId}/local-graph?depth=1|2 into an engine-agnostic local graph model
 * preserving solid hierarchy edges and dashed cross-node link edges.
 */
export function buildLocalGraphModel(response: LocalGraphResponse): LocalGraphAdapterModel {
  const nodeIds = new Set(response.nodes.map((n) => n.id))
  const nodes: LocalGraphAdapterNode[] = response.nodes.map((n) => ({
    id: n.id,
    label: n.name,
    isCenter: n.id === response.centerNodeId,
    colorKey: n.defaultColorKey,
    effectiveTaskCount: n.effectiveTaskCount,
    doneCount: n.doneCount,
    radius: n.id === response.centerNodeId ? 13 : 9,
  }))

  const edges: AdapterGraphEdge[] = []
  const seen = new Set<string>()

  for (const h of response.hierarchyEdges) {
    if (!nodeIds.has(h.parentNodeId) || !nodeIds.has(h.childNodeId)) continue
    const key = `h:${h.parentNodeId}->${h.childNodeId}`
    if (seen.has(key)) continue
    seen.add(key)
    edges.push({
      id: key,
      source: h.parentNodeId,
      target: h.childNodeId,
      kind: 'hierarchy',
    })
  }

  for (const l of response.links) {
    if (!nodeIds.has(l.sourceNodeId) || !nodeIds.has(l.targetNodeId)) continue
    if (l.sourceNodeId === l.targetNodeId) continue
    const key = `l:${[l.sourceNodeId, l.targetNodeId].sort().join('::')}`
    if (seen.has(key)) continue
    seen.add(key)
    edges.push({
      id: `link:${l.id}`,
      source: l.sourceNodeId,
      target: l.targetNodeId,
      kind: 'link',
    })
  }

  return {
    centerNodeId: response.centerNodeId,
    depth: response.depth,
    nodes,
    edges,
  }
}

/** Focus follows ownership edges only. Cross-links and surrounding nodes remain context. */
export function getSubtreeIds(model: KnowledgeGraphModel, nodeId: string): Set<string> {
  const children = new Map<string, string[]>()
  for (const edge of model.edges) {
    if (edge.kind !== 'hierarchy') continue
    const group = children.get(edge.source)
    if (group) group.push(edge.target)
    else children.set(edge.source, [edge.target])
  }
  const ids = new Set<string>()
  const stack = [nodeId]
  while (stack.length) {
    const id = stack.pop()!
    if (ids.has(id)) continue
    ids.add(id)
    for (const child of children.get(id) ?? []) stack.push(child)
  }
  return ids
}
