import type { GraphColorKey } from '@/api/types'
import {
  computeNodeRadius,
  deriveDefaultColorKey,
  ROOT_NODE_RADIUS,
  type AdapterGraphEdge,
  type AdapterGraphNode,
  type KnowledgeGraphModel,
} from './semantics'

export type BenchmarkScale = 100 | 500 | 2000

const DOMAIN_TOPICS = [
  'Computer Systems',
  'Distributed Systems',
  'Algorithms & DS',
  'Database Internals',
  'Compilers',
  'Networking',
  'Machine Learning',
  'Frontend Architecture',
  'Security & Crypto',
  'Operating Systems',
] as const

const SUB_TOPICS = [
  'Core Concepts',
  'Memory Model',
  'Concurrency',
  'Storage Engine',
  'Consensus',
  'Query Planner',
  'Type System',
  'Scheduling',
  'Observability',
  'Case Studies',
  'Benchmarks',
  'Paper Notes',
] as const

/**
 * Deterministic PRNG (Mulberry32) so 100 / 500 / 2000 benchmark datasets are 100% reproducible.
 */
function createSeededRandom(seed: number): () => number {
  let a = seed >>> 0
  return () => {
    a |= 0
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

interface RawCounts {
  done: number
  inProgress: number
  review: number
  todo: number
  backlog: number
}

function generateLeafCounts(targetBucket: GraphColorKey, rand: () => number): RawCounts {
  const pick = (min: number, max: number) => min + Math.floor(rand() * (max - min + 1))
  switch (targetBucket) {
    case 'blue':
      return {
        inProgress: pick(1, 3),
        review: rand() > 0.65 ? 1 : 0,
        done: pick(0, 4),
        todo: pick(0, 3),
        backlog: rand() > 0.6 ? pick(1, 2) : 0,
      }
    case 'yellow':
      return {
        inProgress: 0,
        review: pick(1, 2),
        done: pick(1, 4),
        todo: pick(0, 2),
        backlog: rand() > 0.7 ? 1 : 0,
      }
    case 'green':
      return {
        inProgress: 0,
        review: 0,
        done: pick(1, 5),
        todo: 0,
        backlog: 0, // Must be 0 so node can be green per DEC-030
      }
    case 'purple':
      return {
        inProgress: 0,
        review: 0,
        done: pick(1, 3),
        todo: pick(1, 3),
        backlog: rand() > 0.5 ? pick(1, 2) : 0,
      }
    case 'gray':
    default:
      return rand() > 0.45
        ? { inProgress: 0, review: 0, done: 0, todo: 0, backlog: 0 }
        : { inProgress: 0, review: 0, done: 0, todo: pick(1, 2), backlog: pick(0, 2) }
  }
}

export interface MockGraphSummary {
  totalKnowledgeNodes: number
  totalEdges: number
  maxDepth: number
  statusDistribution: Record<GraphColorKey, number>
}

/**
 * Generates a deterministic hierarchical knowledge graph with `nodeCount` knowledge nodes
 * (plus 1 logical Workspace root = nodeCount + 1 rendered nodes) and realistic subtree-aggregated
 * statistics spanning all 5 DEC-012/DEC-030 status states.
 */
export function generateMockGraph(
  nodeCount: number,
  seed = 20260301,
): KnowledgeGraphModel {
  const count = Math.max(1, Math.floor(nodeCount))
  const rand = createSeededRandom(seed + count * 31)
  const rootId = `mock-root-${count}`

  const topLevelCount = Math.min(count, Math.max(5, Math.min(10, Math.round(Math.sqrt(count) / 2))))
  const buckets: GraphColorKey[] = ['blue', 'yellow', 'green', 'purple', 'gray']

  interface DraftNode {
    id: string
    parentId: string
    label: string
    depth: number
    own: RawCounts
    agg: RawCounts
    children: number[]
  }

  const drafts: DraftNode[] = []

  // Assign each top-level branch a dominant status regime so subtree aggregation preserves all 5 states
  const branchRegime: GraphColorKey[] = []
  for (let i = 0; i < topLevelCount; i++) {
    branchRegime.push(buckets[i % buckets.length]!)
  }

  const nodeRegime: GraphColorKey[] = []

  for (let i = 0; i < count; i++) {
    const id = `mock-node-${i + 1}`
    if (i < topLevelCount) {
      const regime = branchRegime[i]!
      nodeRegime.push(regime)
      const label = `${DOMAIN_TOPICS[i % DOMAIN_TOPICS.length]} ${i >= DOMAIN_TOPICS.length ? i + 1 : ''}`.trim()
      drafts.push({
        id,
        parentId: rootId,
        label,
        depth: 1,
        own: generateLeafCounts(regime, rand),
        agg: { done: 0, inProgress: 0, review: 0, todo: 0, backlog: 0 },
        children: [],
      })
    } else {
      // Pick parent from earlier nodes with bias towards shallow-to-medium depth (max depth ~4-5)
      const maxParentIdx = i - 1
      let parentIdx = Math.floor(rand() * (maxParentIdx + 1))
      if (drafts[parentIdx]!.depth >= 4) {
        parentIdx = Math.floor(rand() * Math.min(topLevelCount * 4, i))
      }
      const parent = drafts[parentIdx]!
      const inheritedRegime = nodeRegime[parentIdx]!

      // Keep green/gray/purple branches consistent so all 5 states remain well-represented after subtree rollup
      let localRegime: GraphColorKey = inheritedRegime
      if (inheritedRegime === 'blue' && rand() > 0.45) {
        localRegime = buckets[Math.floor(rand() * buckets.length)]!
      } else if (inheritedRegime === 'yellow' && rand() > 0.5) {
        localRegime = rand() > 0.5 ? 'green' : 'purple'
      } else if (inheritedRegime === 'purple' && rand() > 0.55) {
        localRegime = rand() > 0.5 ? 'green' : 'gray'
      }

      nodeRegime.push(localRegime)
      const subLabel = `${SUB_TOPICS[i % SUB_TOPICS.length]} #${i + 1}`
      drafts.push({
        id,
        parentId: parent.id,
        label: subLabel,
        depth: parent.depth + 1,
        own: generateLeafCounts(localRegime, rand),
        agg: { done: 0, inProgress: 0, review: 0, todo: 0, backlog: 0 },
        children: [],
      })
      parent.children.push(i)
    }
  }

  // Bottom-up subtree aggregation (since parentIdx < childIdx, reverse order is topological!)
  for (let i = drafts.length - 1; i >= 0; i--) {
    const d = drafts[i]!
    const agg: RawCounts = { ...d.own }
    for (const childIdx of d.children) {
      const c = drafts[childIdx]!.agg
      agg.done += c.done
      agg.inProgress += c.inProgress
      agg.review += c.review
      agg.todo += c.todo
      agg.backlog += c.backlog
    }
    d.agg = agg
  }

  // Aggregate root totals from top-level nodes
  const rootAgg: RawCounts = { done: 0, inProgress: 0, review: 0, todo: 0, backlog: 0 }
  for (let i = 0; i < topLevelCount; i++) {
    const c = drafts[i]!.agg
    rootAgg.done += c.done
    rootAgg.inProgress += c.inProgress
    rootAgg.review += c.review
    rootAgg.todo += c.todo
    rootAgg.backlog += c.backlog
  }

  const rootEffective =
    rootAgg.done + rootAgg.inProgress + rootAgg.review + rootAgg.todo + rootAgg.backlog

  const nodes: AdapterGraphNode[] = [
    {
      id: rootId,
      parentId: null,
      label: `Benchmark (${count})`,
      isRoot: true,
      depth: 0,
      effectiveTaskCount: rootEffective,
      doneCount: rootAgg.done,
      inProgressCount: rootAgg.inProgress,
      reviewCount: rootAgg.review,
      todoCount: rootAgg.todo,
      backlogCount: rootAgg.backlog,
      completionRate: rootEffective > 0 ? rootAgg.done / rootEffective : null,
      colorKey: deriveDefaultColorKey({
        effectiveTaskCount: rootEffective,
        doneCount: rootAgg.done,
        inProgressCount: rootAgg.inProgress,
        reviewCount: rootAgg.review,
      }),
      radius: ROOT_NODE_RADIUS,
    },
  ]

  const edges: AdapterGraphEdge[] = []

  for (const d of drafts) {
    const effective =
      d.agg.done + d.agg.inProgress + d.agg.review + d.agg.todo + d.agg.backlog
    const colorKey = deriveDefaultColorKey({
      effectiveTaskCount: effective,
      doneCount: d.agg.done,
      inProgressCount: d.agg.inProgress,
      reviewCount: d.agg.review,
    })

    nodes.push({
      id: d.id,
      parentId: d.parentId,
      label: d.label,
      isRoot: false,
      depth: d.depth,
      effectiveTaskCount: effective,
      doneCount: d.agg.done,
      inProgressCount: d.agg.inProgress,
      reviewCount: d.agg.review,
      todoCount: d.agg.todo,
      backlogCount: d.agg.backlog,
      completionRate: effective > 0 ? d.agg.done / effective : null,
      colorKey,
      radius: computeNodeRadius(effective),
    })

    edges.push({
      id: `${d.parentId}->${d.id}`,
      source: d.parentId,
      target: d.id,
      kind: 'hierarchy',
    })
  }

  return {
    rootId,
    workspaceName: `Benchmark (${count})`,
    nodes,
    edges,
  }
}

export function summarizeGraphModel(model: KnowledgeGraphModel): MockGraphSummary {
  const statusDistribution: Record<GraphColorKey, number> = {
    blue: 0,
    yellow: 0,
    green: 0,
    purple: 0,
    gray: 0,
  }
  let maxDepth = 0
  let totalKnowledgeNodes = 0

  for (const node of model.nodes) {
    if (node.isRoot) continue
    totalKnowledgeNodes++
    statusDistribution[node.colorKey]++
    if (node.depth > maxDepth) maxDepth = node.depth
  }

  return {
    totalKnowledgeNodes,
    totalEdges: model.edges.length,
    maxDepth,
    statusDistribution,
  }
}
