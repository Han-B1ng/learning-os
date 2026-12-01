import type { KnowledgeGraphModel } from './semantics'

export interface NodePosition {
  x: number
  y: number
}

/**
 * Deterministic O(N) radial tree layout for KnowledgeGraphModel.
 * Places the logical root at (0, 0) and distributes subtrees proportionally to leaf count,
 * ensuring zero-freeze layout even at 2,000+ nodes.
 */
export function computeRadialTreeLayout(
  model: KnowledgeGraphModel,
): Map<string, NodePosition> {
  const positions = new Map<string, NodePosition>()
  if (model.nodes.length === 0) return positions

  const childrenMap = new Map<string, string[]>()
  for (const edge of model.edges) {
    if (edge.kind !== 'hierarchy') continue
    const kids = childrenMap.get(edge.source)
    if (kids) kids.push(edge.target)
    else childrenMap.set(edge.source, [edge.target])
  }

  // Compute leaf weights bottom-up via iterative post-order traversal
  const leafWeight = new Map<string, number>()
  const order: string[] = []
  const stack: string[] = [model.rootId]
  const visited = new Set<string>()

  while (stack.length > 0) {
    const id = stack.pop()!
    if (visited.has(id)) continue
    visited.add(id)
    order.push(id)
    const kids = childrenMap.get(id)
    if (kids) {
      for (const k of kids) stack.push(k)
    }
  }

  for (let i = order.length - 1; i >= 0; i--) {
    const id = order[i]!
    const kids = childrenMap.get(id)
    if (!kids || kids.length === 0) {
      leafWeight.set(id, 1)
    } else {
      let sum = 0
      for (const k of kids) sum += leafWeight.get(k) ?? 1
      leafWeight.set(id, sum)
    }
  }

  const totalNodes = model.nodes.length
  // Scale ring radius gracefully for 10, 100, 500, and 2000 nodes
  const baseRingGap =
    totalNodes > 1000 ? 220 : totalNodes > 300 ? 175 : totalNodes > 60 ? 140 : 125

  positions.set(model.rootId, { x: 0, y: 0 })

  const pending = [{ id: model.rootId, depth: 1, start: -Math.PI / 2, end: Math.PI * 1.5 }]
  while (pending.length) {
    const { id, depth, start, end } = pending.pop()!
    const kids = childrenMap.get(id)
    if (!kids?.length) continue
    const weight = kids.reduce((sum, child) => sum + (leafWeight.get(child) ?? 1), 0)
    const radius = depth * baseRingGap * (depth > 2 && totalNodes > 300 ? 1.12 : 1)
    let cursor = start

    for (const child of kids) {
      const span = ((end - start) * (leafWeight.get(child) ?? 1)) / weight
      const angle = cursor + span / 2
      if (!positions.has(child)) {
        positions.set(child, {
          x: Math.round(Math.cos(angle) * radius * 10) / 10,
          y: Math.round(Math.sin(angle) * radius * 10) / 10,
        })
        pending.push({ id: child, depth: depth + 1, start: cursor, end: cursor + span })
      }
      cursor += span
    }
  }

  // Safety fallback for any disconnected nodes
  let orphanIdx = 0
  for (const node of model.nodes) {
    if (!positions.has(node.id)) {
      const angle = (orphanIdx * Math.PI * 2) / Math.max(1, model.nodes.length)
      positions.set(node.id, {
        x: Math.cos(angle) * baseRingGap,
        y: Math.sin(angle) * baseRingGap,
      })
      orphanIdx++
    }
  }

  // Respect persisted pinned coordinates (Pin locks node position over automatic layout)
  for (const node of model.nodes) {
    if (!node.isRoot && typeof node.pinnedX === 'number' && Number.isFinite(node.pinnedX) &&
      typeof node.pinnedY === 'number' && Number.isFinite(node.pinnedY)) {
      positions.set(node.id, { x: node.pinnedX, y: node.pinnedY })
    }
  }

  return positions
}
