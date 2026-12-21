import { apiClient } from './client'
import type { KnowledgeSearchHit, UUID, WorkspaceGraphResponse } from './types'

export async function getWorkspaceGraph(
  workspaceId: UUID,
  options?: { includeArchived?: boolean },
): Promise<WorkspaceGraphResponse> {
  const { data } = await apiClient.get<WorkspaceGraphResponse>(
    `/api/v1/workspaces/${workspaceId}/graph`,
    { params: options?.includeArchived ? { includeArchived: true } : undefined },
  )
  return data
}

export async function searchKnowledge(workspaceId: UUID, q: string, signal: AbortSignal): Promise<KnowledgeSearchHit[]> {
  const { data } = await apiClient.get<KnowledgeSearchHit[]>(
    `/api/v1/workspaces/${workspaceId}/graph/search`,
    { params: { q }, signal },
  )
  return data
}
