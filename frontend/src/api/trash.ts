import { apiClient } from './client'
import type { UUID, WorkspaceTrashResponse } from './types'

export async function getWorkspaceTrash(workspaceId: UUID): Promise<WorkspaceTrashResponse> {
  const { data } = await apiClient.get<WorkspaceTrashResponse>(`/api/v1/workspaces/${workspaceId}/trash`)
  return data
}
