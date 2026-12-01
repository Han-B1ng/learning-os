import { computeRadialTreeLayout, type NodePosition } from './layout'
import type { KnowledgeGraphModel } from './semantics'

export interface GraphForces {
  repulsion: number
  linkDistance: number
  gravity: number
}

export const DEFAULT_FORCES: GraphForces = { repulsion: 1, linkDistance: 105, gravity: 1 }

interface Body extends NodePosition {
  vx: number
  vy: number
  radius: number
  pin: NodePosition | null
}

const CELL_SIZE = 150
const MAX_COORDINATE = 1_000_000

function validPosition(x: number | null | undefined, y: number | null | undefined): NodePosition | null {
  return typeof x === 'number' && typeof y === 'number' &&
    Number.isFinite(x) && Number.isFinite(y) ? { x, y } : null
}

export function createForceLayout(
  fullModel: KnowledgeGraphModel,
  model = fullModel,
  previous?: ReadonlyMap<string, NodePosition>,
) {
  const seed = computeRadialTreeLayout(fullModel)
  const large = model.nodes.length >= 300
  const bodies = new Map<string, Body>()
  for (const node of model.nodes) {
    const pin = node.isRoot ? { x: 0, y: 0 } : validPosition(node.pinnedX, node.pinnedY)
    const old = previous?.get(node.id)
    const radial = seed.get(node.id) ?? { x: 0, y: 0 }
    const compact = { x: radial.x * 0.65, y: radial.y * 0.65 }
    const start = pin ?? validPosition(old?.x, old?.y) ?? compact
    bodies.set(node.id, { ...start, pin, vx: 0, vy: 0, radius: node.radius })
  }

  const nodes = [...bodies.values()]
  const links = model.edges.flatMap((edge) => {
    const source = bodies.get(edge.source)
    const target = bodies.get(edge.target)
    return source && target && source !== target ? [{ source, target, cross: edge.kind === 'link' }] : []
  })
  const incident = new Map<Body, typeof links>()
  for (const link of links) {
    for (const body of [link.source, link.target]) {
      const nearby = incident.get(body)
      if (nearby) nearby.push(link)
      else incident.set(body, [link])
    }
  }
  let heat = nodes.some((node) => !node.pin) ? 1 : 0
  let dragged: Body | undefined

  function repel(a: Body, b: Body, scale: number, radiusScale: number) {
    let dx = b.x - a.x
    const dy = b.y - a.y
    // Deterministically separate coincident nodes, including old fixed coordinates.
    if (dx === 0 && dy === 0) dx = 0.1
    const distance = Math.hypot(dx, dy)
    const overlap = Math.max(0, (a.radius + b.radius) * radiusScale + 5 - distance)
    const strength = (scale / Math.max(100, distance * distance) + overlap * 0.10) / distance
    a.vx -= dx * strength
    a.vy -= dy * strength
    b.vx += dx * strength
    b.vy += dy * strength
  }

  function repelNearby(scale: number, radiusScale: number) {
    const columns = new Map<number, Map<number, Body[]>>()
    for (const node of nodes) {
      const col = Math.floor(Math.max(-MAX_COORDINATE, Math.min(MAX_COORDINATE, node.x)) / CELL_SIZE)
      const row = Math.floor(Math.max(-MAX_COORDINATE, Math.min(MAX_COORDINATE, node.y)) / CELL_SIZE)
      // Apply local forces once per pair. The spring network and gravity organize distant groups.
      for (let x = col - 1; x <= col + 1; x++) {
        const rows = columns.get(x)
        if (!rows) continue
        for (let y = row - 1; y <= row + 1; y++) {
          for (const earlier of rows.get(y) ?? []) {
            if (Math.abs(node.x - earlier.x) <= CELL_SIZE && Math.abs(node.y - earlier.y) <= CELL_SIZE) {
              repel(node, earlier, scale, radiusScale)
            }
          }
        }
      }
      let rows = columns.get(col)
      if (!rows) {
        rows = new Map()
        columns.set(col, rows)
      }
      const cell = rows.get(row)
      if (cell) cell.push(node)
      else rows.set(row, [node])
    }
  }

  function step(forces: GraphForces, radiusScale = 1): boolean {
    if (heat === 0) return false
    const strength = 1850 * forces.repulsion
    const localDrag = large && dragged
    const activeLinks = localDrag ? incident.get(localDrag) ?? [] : links
    const activeNodes = localDrag
      ? new Set([localDrag, ...activeLinks.map(({ source, target }) => source === localDrag ? target : source)])
      : nodes
    if (large) {
      if (!localDrag) repelNearby(strength, radiusScale)
    } else {
      for (const [index, node] of nodes.entries()) {
        for (let other = index + 1; other < nodes.length; other++) {
          repel(node, nodes[other]!, strength, radiusScale)
        }
      }
    }

    for (const { source, target, cross } of activeLinks) {
      const dx = target.x - source.x
      const dy = target.y - source.y
      const distance = Math.hypot(dx, dy) || 1
      const desired = Math.max(
        forces.linkDistance * (cross ? 1.7 : 1),
        (source.radius + target.radius) * radiusScale + 12,
      )
      const pull = (distance - desired) * (cross ? 0.012 : 0.055) / distance
      source.vx += dx * pull
      source.vy += dy * pull
      target.vx -= dx * pull
      target.vy -= dy * pull
    }
    for (const node of activeNodes) {
      if (node.pin || node === dragged) {
        node.vx = 0
        node.vy = 0
        continue
      }
      node.vx = (node.vx - node.x * forces.gravity * 0.0025) * 0.69
      node.vy = (node.vy - node.y * forces.gravity * 0.0025) * 0.69
      const speed = Math.hypot(node.vx, node.vy)
      const movement = Math.min(1, 25 / speed) * heat
      node.x = Math.max(-MAX_COORDINATE, Math.min(MAX_COORDINATE, node.x + node.vx * movement))
      node.y = Math.max(-MAX_COORDINATE, Math.min(MAX_COORDINATE, node.y + node.vy * movement))
    }
    heat *= large ? 0.89 : 0.956
    if (dragged) heat = Math.max(heat, 0.55)
    else if (heat < 0.04) heat = 0
    return heat > 0
  }

  return {
    positions: bodies as ReadonlyMap<string, NodePosition>,
    get active() { return heat > 0 },
    warm(amount = 1) { if (nodes.length) heat = Math.max(heat, amount) },
    step,
    drag(id: string, position: NodePosition) {
      const node = bodies.get(id)
      if (!node || id === model.rootId || !validPosition(position.x, position.y)) return
      dragged = node
      node.x = position.x
      node.y = position.y
      heat = Math.max(heat, 0.8)
    },
    release() {
      if (!dragged) return
      if (dragged.pin) Object.assign(dragged, dragged.pin)
      dragged = undefined
    },
    setAnchor(id: string, position: NodePosition | null) {
      const node = bodies.get(id)
      if (!node || id === model.rootId) return
      node.pin = position && validPosition(position.x, position.y)
      if (node.pin) Object.assign(node, node.pin)
    },
  }
}
