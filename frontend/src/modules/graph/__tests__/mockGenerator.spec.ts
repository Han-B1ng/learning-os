import { describe, expect, it } from 'vitest'
import { computeRadialTreeLayout } from '../layout'
import {
  generateMockGraph,
  summarizeGraphModel,
  type BenchmarkScale,
} from '../mockGenerator'
import { GRAPH_STATUS_ORDER } from '../semantics'

describe('generateMockGraph (HAN-203 100/500/2000 benchmark generator)', () => {
  const scales: BenchmarkScale[] = [100, 500, 2000]

  it.each(scales)(
    'generates exact structure and all 5 status states for %i nodes',
    (scale) => {
      const model = generateMockGraph(scale)
      const summary = summarizeGraphModel(model)

      // scale knowledge nodes + 1 logical root
      expect(model.nodes).toHaveLength(scale + 1)
      expect(model.edges).toHaveLength(scale)
      expect(summary.totalKnowledgeNodes).toBe(scale)
      expect(summary.totalEdges).toBe(scale)
      expect(summary.maxDepth).toBeGreaterThanOrEqual(2)

      // Verify all edge endpoints exist in nodes
      const nodeIds = new Set(model.nodes.map((n) => n.id))
      for (const edge of model.edges) {
        expect(nodeIds.has(edge.source)).toBe(true)
        expect(nodeIds.has(edge.target)).toBe(true)
        expect(edge.source).not.toBe(edge.target)
      }

      // Every 5-state semantic bucket must be represented
      for (const colorKey of GRAPH_STATUS_ORDER) {
        expect(summary.statusDistribution[colorKey]).toBeGreaterThan(0)
      }
    },
  )

  it('is 100% deterministic for the same scale and seed', () => {
    const a = generateMockGraph(100, 20260301)
    const b = generateMockGraph(100, 20260301)

    expect(a.nodes).toEqual(b.nodes)
    expect(a.edges).toEqual(b.edges)
  })

  it('computes finite radial tree coordinates for 2000 nodes with root at origin', () => {
    const model = generateMockGraph(2000)
    const positions = computeRadialTreeLayout(model)

    expect(positions.size).toBe(2001)
    expect(positions.get(model.rootId)).toEqual({ x: 0, y: 0 })

    for (const node of model.nodes) {
      const pos = positions.get(node.id)
      expect(pos).toBeDefined()
      expect(Number.isFinite(pos!.x)).toBe(true)
      expect(Number.isFinite(pos!.y)).toBe(true)
    }
  })
})
