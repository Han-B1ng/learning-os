import { apiClient } from './client'
import type { UUID, WorkspaceGraphResponse } from './types'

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
