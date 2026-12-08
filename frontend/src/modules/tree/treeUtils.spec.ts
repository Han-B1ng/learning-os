import { describe, expect, it } from 'vitest'
import type { KnowledgeTreeNodeResponse } from '@/api/types'
import { collectDescendantIds, favoriteTreeOptions, flattenKnowledgeTree } from './treeUtils'

function node(id: string, isFavorite: boolean, children: KnowledgeTreeNodeResponse[] = []): KnowledgeTreeNodeResponse {
  return {
    id, name: id, isFavorite, children, workspaceId: 'ws', version: 0, sort: 0,
    parentId: null, description: null, icon: null, pinnedX: null, pinnedY: null, archivedAt: null,
    createdAt: '2026-11-30T00:00:00Z', updatedAt: '2026-11-30T00:00:00Z',
  }
}

describe('knowledge tree navigation', () => {
  it('includes favorites inside unstarred ancestors and reflects unstar immediately on fresh data', () => {
    const child = node('Reader', true)
    const data = [node('Databases', false, [node('SQL', false, [child])]), node('OS', true)]
    const favorites = () => favoriteTreeOptions(flattenKnowledgeTree(data)).map(({ pathLabel }) => pathLabel)
    expect(favorites()).toEqual(['Databases / SQL / Reader', 'OS'])
    child.isFavorite = false
    expect(favorites()).toEqual(['OS'])
  })

  it('collects descendants through every depth for subtree move guards', () => {
    expect(collectDescendantIds(node('a', false, [node('b', true, [node('c', true)])]))).toEqual(new Set(['b', 'c']))
  })
})
