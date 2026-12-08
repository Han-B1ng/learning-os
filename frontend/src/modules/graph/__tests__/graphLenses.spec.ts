import { describe, expect, it } from 'vitest'
import type { GraphLinkResponse, GraphNodeResponse, LocalGraphResponse } from '@/api/types'
import { computeRadialTreeLayout } from '../layout'
import {
  buildGraphModelFromApi,
  buildLocalGraphModel,
  computeGraphLenses,
} from '../semantics'

function makeGraphNode(overrides: Partial<GraphNodeResponse>): GraphNodeResponse {
  return {
    id: 'n-1',
    parentId: null,
    name: '节点',
    icon: null,
    isFavorite: false,
    pinnedX: null,
    pinnedY: null,
    archivedAt: null,
    sort: 0,
    effectiveTaskCount: 0,
    doneCount: 0,
    inProgressCount: 0,
    reviewCount: 0,
    todoCount: 0,
    backlogCount: 0,
    completionRate: null,
    defaultColorKey: 'gray',
    ...overrides,
  }
}

describe('graph lenses, local graph adapter, and pinned layout', () => {
  it('identifies island nodes and bottleneck nodes accurately', () => {
    const apiNodes: GraphNodeResponse[] = [
      makeGraphNode({ id: 'n-db', name: '数据库', reviewCount: 0 }),
      makeGraphNode({ id: 'n-sql', parentId: 'n-db', name: 'SQL 深入', reviewCount: 1 }),
      makeGraphNode({ id: 'n-os', name: '文件系统与日志', reviewCount: 0 }),
      makeGraphNode({ id: 'n-island', name: '孤立笔记板块', reviewCount: 0 }),
      makeGraphNode({ id: 'n-blocked', name: '阻塞板块', reviewCount: 0 }),
    ]
    const apiLinks: GraphLinkResponse[] = [
      { id: 'l-1', sourceNodeId: 'n-sql', targetNodeId: 'n-os', createdAt: '2026-11-30T00:00:00Z' },
    ]

    const model = buildGraphModelFromApi('ws-1', '个人学习空间', apiNodes, apiLinks)
    const { islandNodeIds, bottleneckNodeIds } = computeGraphLenses(model, new Set(['n-blocked']))

    // n-db has child n-sql; n-sql & n-os have cross-node link -> not islands
    expect(islandNodeIds.has('n-db')).toBe(false)
    expect(islandNodeIds.has('n-sql')).toBe(false)
    expect(islandNodeIds.has('n-os')).toBe(false)
    // n-island & n-blocked have neither children nor links -> islands
    expect(islandNodeIds.has('n-island')).toBe(true)
    expect(islandNodeIds.has('n-blocked')).toBe(true)

    // n-sql has reviewCount > 0; n-blocked is in blockedNodeIds -> bottlenecks
    expect(bottleneckNodeIds.has('n-sql')).toBe(true)
    expect(bottleneckNodeIds.has('n-blocked')).toBe(true)
    expect(bottleneckNodeIds.has('n-island')).toBe(false)
  })

  it('adapts local graph response with solid hierarchy edges and dashed link edges', () => {
    const response: LocalGraphResponse = {
      workspaceId: 'ws-1',
      centerNodeId: 'n-sql',
      depth: 1,
      nodes: [
        makeGraphNode({ id: 'n-db', name: '数据库' }),
        makeGraphNode({ id: 'n-sql', parentId: 'n-db', name: 'SQL 深入', effectiveTaskCount: 5, doneCount: 2 }),
        makeGraphNode({ id: 'n-os', name: '文件系统与日志' }),
      ],
      hierarchyEdges: [{ parentNodeId: 'n-db', childNodeId: 'n-sql' }],
      links: [{ id: 'l-1', sourceNodeId: 'n-sql', targetNodeId: 'n-os', createdAt: '2026-11-30T00:00:00Z' }],
    }

    const adapted = buildLocalGraphModel(response)
    expect(adapted.centerNodeId).toBe('n-sql')
    expect(adapted.nodes.find((n) => n.id === 'n-sql')?.isCenter).toBe(true)
    expect(adapted.edges.find((e) => e.kind === 'hierarchy')).toMatchObject({
      source: 'n-db',
      target: 'n-sql',
    })
    expect(adapted.edges.find((e) => e.kind === 'link')).toMatchObject({
      source: 'n-sql',
      target: 'n-os',
    })
  })

  it('locks pinnedX / pinnedY coordinates during radial tree layout', () => {
    const apiNodes: GraphNodeResponse[] = [
      makeGraphNode({ id: 'n-pinned', name: '固定板块', pinnedX: 320.5, pinnedY: -140.2 }),
      makeGraphNode({ id: 'n-auto', name: '自动板块' }),
    ]
    const model = buildGraphModelFromApi('ws-1', '个人学习空间', apiNodes)
    const positions = computeRadialTreeLayout(model)

    expect(positions.get('n-pinned')).toEqual({ x: 320.5, y: -140.2 })
    expect(positions.get('n-auto')).toBeDefined()
  })
})
