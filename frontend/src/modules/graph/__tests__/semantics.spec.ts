import { describe, expect, it } from 'vitest'
import {
  buildGraphModelFromApi,
  computeNodeRadius,
  deriveDefaultColorKey,
  extractSubtreeModel,
  formatCompletionRate,
  GRAPH_SEMANTIC_DISCLAIMER,
  GRAPH_STATUS_META,
  GRAPH_STATUS_ORDER,
  NODE_RADIUS_MAX,
  NODE_RADIUS_MIN,
} from '../semantics'

describe('computeNodeRadius (nonlinear node sizing)', () => {
  it('returns minimum radius for 0, negative, or non-finite counts', () => {
    expect(computeNodeRadius(0)).toBe(NODE_RADIUS_MIN)
    expect(computeNodeRadius(-5)).toBe(NODE_RADIUS_MIN)
    expect(computeNodeRadius(Number.NaN)).toBe(NODE_RADIUS_MIN)
  })

  it('scales monotonically and nonlinearly (sub-linear / logarithmic growth)', () => {
    const r0 = computeNodeRadius(0)
    const r1 = computeNodeRadius(1)
    const r5 = computeNodeRadius(5)
    const r20 = computeNodeRadius(20)
    const r100 = computeNodeRadius(100)

    expect(r1).toBeGreaterThan(r0)
    expect(r5).toBeGreaterThan(r1)
    expect(r20).toBeGreaterThan(r5)
    expect(r100).toBeGreaterThan(r20)

    // Diminishing marginal growth: +10 from 0 grows more than +10 from 10
    const delta0to10 = computeNodeRadius(10) - computeNodeRadius(0)
    const delta10to20 = computeNodeRadius(20) - computeNodeRadius(10)
    expect(delta0to10).toBeGreaterThan(delta10to20)
  })

  it('caps radius at NODE_RADIUS_MAX for very large task counts', () => {
    expect(computeNodeRadius(500)).toBe(NODE_RADIUS_MAX)
    expect(computeNodeRadius(10_000)).toBe(NODE_RADIUS_MAX)
  })
})

describe('deriveDefaultColorKey (DEC-012 / DEC-030 5-state priority)', () => {
  it('returns blue when any inProgress task exists, overriding review/done', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 5,
        inProgressCount: 1,
        reviewCount: 2,
        doneCount: 2,
      }),
    ).toBe('blue')
  })

  it('returns yellow when no inProgress task exists and review > 0', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 4,
        inProgressCount: 0,
        reviewCount: 1,
        doneCount: 3,
      }),
    ).toBe('yellow')
  })

  it('returns green only when effectiveTaskCount > 0 and all effective tasks are done', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 3,
        inProgressCount: 0,
        reviewCount: 0,
        doneCount: 3,
      }),
    ).toBe('green')
  })

  it('never returns green when undecided backlog tasks remain in effectiveTaskCount (DEC-030)', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 4, // 3 done + 1 backlog
        inProgressCount: 0,
        reviewCount: 0,
        doneCount: 3,
        backlogCount: 1,
      }),
    ).toBe('purple')
  })

  it('returns purple for partial completion with no inProgress or review', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 5,
        inProgressCount: 0,
        reviewCount: 0,
        doneCount: 2,
        todoCount: 3,
      }),
    ).toBe('purple')
  })

  it('returns gray for empty nodes or nodes with only todo/backlog tasks', () => {
    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 0,
        inProgressCount: 0,
        reviewCount: 0,
        doneCount: 0,
      }),
    ).toBe('gray')

    expect(
      deriveDefaultColorKey({
        effectiveTaskCount: 3,
        inProgressCount: 0,
        reviewCount: 0,
        doneCount: 0,
        todoCount: 2,
        backlogCount: 1,
      }),
    ).toBe('gray')
  })
})

describe('accessible status metadata and graph model builders', () => {
  it('provides non-color symbols and labels for all 5 graph states', () => {
    expect(GRAPH_STATUS_ORDER).toEqual(['blue', 'yellow', 'green', 'purple', 'gray'])
    for (const key of GRAPH_STATUS_ORDER) {
      const meta = GRAPH_STATUS_META[key]
      expect(meta.label.length).toBeGreaterThan(0)
      expect(meta.shortBadge.length).toBeGreaterThan(0)
      expect(meta.symbol.length).toBeGreaterThan(0)
      expect(meta.light.fill).toMatch(/^#/)
      expect(meta.dark.fill).toMatch(/^#/)
    }
    expect(GRAPH_SEMANTIC_DISCLAIMER).toContain('Backlog')
    expect(GRAPH_SEMANTIC_DISCLAIMER).toContain('不代表知识掌握度')
  })

  it('formats completion rate safely for null and numeric ratios', () => {
    expect(formatCompletionRate(null)).toBe('—')
    expect(formatCompletionRate(undefined)).toBe('—')
    expect(formatCompletionRate(0)).toBe('0%')
    expect(formatCompletionRate(0.666)).toBe('67%')
    expect(formatCompletionRate(1)).toBe('100%')
  })

  it('builds logical root, hierarchy edges, and supports subtree focus extraction', () => {
    const model = buildGraphModelFromApi('ws-1', 'Systems', [
      {
        id: 'n1',
        parentId: null,
        name: 'OS',
        icon: null,
        isFavorite: false,
        pinnedX: null,
        pinnedY: null,
        archivedAt: null,
        sort: 0,
        effectiveTaskCount: 4,
        doneCount: 2,
        inProgressCount: 1,
        reviewCount: 0,
        todoCount: 1,
        backlogCount: 0,
        completionRate: 0.5,
        defaultColorKey: 'blue',
      },
      {
        id: 'n2',
        parentId: 'n1',
        name: 'Virtual Memory',
        icon: null,
        isFavorite: false,
        pinnedX: null,
        pinnedY: null,
        archivedAt: null,
        sort: 0,
        effectiveTaskCount: 2,
        doneCount: 2,
        inProgressCount: 0,
        reviewCount: 0,
        todoCount: 0,
        backlogCount: 0,
        completionRate: 1,
        defaultColorKey: 'green',
      },
      {
        id: 'n3',
        parentId: null,
        name: 'Networking',
        icon: null,
        isFavorite: false,
        pinnedX: null,
        pinnedY: null,
        archivedAt: null,
        sort: 1,
        effectiveTaskCount: 0,
        doneCount: 0,
        inProgressCount: 0,
        reviewCount: 0,
        todoCount: 0,
        backlogCount: 0,
        completionRate: null,
        defaultColorKey: 'gray',
      },
    ])

    expect(model.nodes).toHaveLength(4) // root + 3 nodes
    expect(model.edges).toHaveLength(3)
    expect(model.nodes[0]?.isRoot).toBe(true)
    expect(model.nodes[0]?.label).toBe('Systems')

    const focused = extractSubtreeModel(model, 'n1')
    expect(focused.rootId).toBe('n1')
    expect(focused.nodes.map((n) => n.id)).toEqual(['n1', 'n2'])
    expect(focused.edges).toHaveLength(1)
    expect(focused.edges[0]?.source).toBe('n1')
    expect(focused.edges[0]?.target).toBe('n2')
  })
})
