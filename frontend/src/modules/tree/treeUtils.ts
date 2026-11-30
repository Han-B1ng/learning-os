import type { KnowledgeTreeNodeResponse, UUID } from '@/api/types'

export interface FlatTreeOption {
  id: UUID
  name: string
  depth: number
  pathLabel: string
  node: KnowledgeTreeNodeResponse
}

export function flattenKnowledgeTree(
  nodes: KnowledgeTreeNodeResponse[],
  depth = 0,
  parentPath = '',
): FlatTreeOption[] {
  const result: FlatTreeOption[] = []
  for (const node of nodes) {
    const pathLabel = parentPath ? `${parentPath} / ${node.name}` : node.name
    result.push({ id: node.id, name: node.name, depth, pathLabel, node })
    if (node.children?.length) {
      result.push(...flattenKnowledgeTree(node.children, depth + 1, pathLabel))
    }
  }
  return result
}

export function findTreeNodeById(
  nodes: KnowledgeTreeNodeResponse[],
  targetId: UUID,
): KnowledgeTreeNodeResponse | null {
  for (const node of nodes) {
    if (node.id === targetId) return node
    if (node.children?.length) {
      const found = findTreeNodeById(node.children, targetId)
      if (found) return found
    }
  }
  return null
}

export function collectDescendantIds(node: KnowledgeTreeNodeResponse): Set<UUID> {
  const ids = new Set<UUID>()
  const walk = (current: KnowledgeTreeNodeResponse) => {
    for (const child of current.children ?? []) {
      ids.add(child.id)
      walk(child)
    }
  }
  walk(node)
  return ids
}

export function favoriteTreeOptions(options: FlatTreeOption[]) {
  return options.filter(({ node }) => node.isFavorite)
}
