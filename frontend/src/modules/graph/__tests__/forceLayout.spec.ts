import { describe, expect, it } from 'vitest'
import { createForceLayout, DEFAULT_FORCES } from '../forceLayout'
import { generateMockGraph, type BenchmarkScale } from '../mockGenerator'
import { getSubtreeIds, type AdapterGraphNode, type KnowledgeGraphModel } from '../semantics'
import type { NodePosition } from '../layout'

function sampleGraph(): KnowledgeGraphModel {
  const sample = generateMockGraph(100).nodes[0]!
  function node(id: string, parentId: string | null, depth: number): AdapterGraphNode {
    return { ...sample, id, label: id, parentId, depth, isRoot: parentId === null, radius: 11 }
  }
  return {
    rootId: 'root',
    workspaceName: 'Test',
    nodes: [node('root', null, 0), node('a', 'root', 1), node('b', 'a', 2), node('c', 'root', 1)],
    edges: [
      { id: 'root-a', source: 'root', target: 'a', kind: 'hierarchy' },
      { id: 'a-b', source: 'a', target: 'b', kind: 'hierarchy' },
      { id: 'root-c', source: 'root', target: 'c', kind: 'hierarchy' },
      { id: 'b-c', source: 'b', target: 'c', kind: 'link' },
    ],
  }
}

function settle(layout: ReturnType<typeof createForceLayout>, budget: number) {
  for (let i = 0; i < budget && layout.active; i++) layout.step(DEFAULT_FORCES)
  expect(layout.active).toBe(false)
}

function displacement(a: NodePosition, b: NodePosition) {
  return Math.hypot(a.x - b.x, a.y - b.y)
}

describe('force layout', () => {
  const sizes: BenchmarkScale[] = [100, 500, 2000]
  it.each(sizes)('settles at benchmark scale %i with finite coordinates', (size) => {
    const model = generateMockGraph(size)
    const layout = createForceLayout(model)
    settle(layout, size >= 300 ? 30 : 75)
    expect(layout.positions.size).toBe(size + 1)
    expect(layout.positions.get(model.rootId)).toMatchObject({ x: 0, y: 0 })
    for (const point of layout.positions.values()) {
      expect(Number.isFinite(point.x) && Number.isFinite(point.y)).toBe(true)
    }
  })

  it('pulls a direct neighbor as a dragged node follows the pointer', () => {
    const layout = createForceLayout(sampleGraph())
    settle(layout, 75)
    const before = { ...layout.positions.get('b')! }
    const start = layout.positions.get('a')!
    const target = { x: start.x, y: start.y + 240 }
    layout.drag('a', target)
    for (let i = 0; i < 12; i++) layout.step(DEFAULT_FORCES)
    expect(layout.positions.get('a')).toMatchObject(target)
    expect(displacement(before, layout.positions.get('b')!)).toBeGreaterThan(25)
    layout.release()
    settle(layout, 75)
    expect(displacement(target, layout.positions.get('a')!)).toBeGreaterThan(25)
  })

  it('keeps persisted pins fixed and restores them after a cancelled drag', () => {
    const model = sampleGraph()
    Object.assign(model.nodes[2]!, { pinnedX: 25, pinnedY: -160 })
    const layout = createForceLayout(model)
    settle(layout, 75)
    expect(layout.positions.get('b')).toMatchObject({ x: 25, y: -160 })
    layout.drag('b', { x: 200, y: 300 })
    layout.release()
    expect(layout.positions.get('b')).toMatchObject({ x: 25, y: -160 })
    layout.setAnchor('b', null)
    layout.warm()
    settle(layout, 75)
    expect(layout.positions.get('b')).not.toMatchObject({ x: 25, y: -160 })
  })

  it('handles a hidden root, a dangling edge, invalid pins and coincident positions', () => {
    const full = sampleGraph()
    const visible = {
      ...full,
      nodes: full.nodes.slice(1).map((node) => ({ ...node, pinnedX: Infinity, pinnedY: 0 })),
      edges: [...full.edges, { id: 'missing', source: 'b', target: 'missing', kind: 'hierarchy' as const }],
    }
    const seed = new Map(visible.nodes.map((node) => [node.id, { x: 0, y: 0 }]))
    const layout = createForceLayout(full, visible, seed)
    settle(layout, 75)
    expect(layout.positions.has('root')).toBe(false)
    expect(displacement(layout.positions.get('a')!, layout.positions.get('b')!)).toBeGreaterThan(10)
    const empty = createForceLayout({ ...visible, nodes: [] })
    expect(empty.step(DEFAULT_FORCES)).toBe(false)
  })

  it('includes only hierarchical descendants in the focus layer', () => {
    expect(getSubtreeIds(sampleGraph(), 'a')).toEqual(new Set(['a', 'b']))
  })
})
