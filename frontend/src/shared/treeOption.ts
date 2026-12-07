import type { KnowledgeTreeNodeResponse, UUID } from '@/api/types'

export interface FlatTreeOption {
  id: UUID
  name: string
  depth: number
  pathLabel: string
  node: KnowledgeTreeNodeResponse
}
