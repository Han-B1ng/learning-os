import { apiClient } from './client'
import type { UUID, WorkspaceGraphResponse } from './types'

export async function getWorkspaceGraph(
  workspaceId: UUID,
): Promise<WorkspaceGraphResponse> {
  const { data } = await apiClient.get<WorkspaceGraphResponse>(
    `/api/v1/workspaces/${workspaceId}/graph`,
  )
  return data
}
