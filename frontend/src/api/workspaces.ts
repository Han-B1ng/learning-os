import { apiClient } from './client'
import type {
  CreateWorkspaceRequest,
  UpdateWorkspaceRequest,
  UUID,
  WorkspaceResponse,
} from './types'

export async function listWorkspaces(): Promise<WorkspaceResponse[]> {
  const { data } = await apiClient.get<WorkspaceResponse[]>('/api/v1/workspaces')
  return data
}

export async function createWorkspace(
  payload: CreateWorkspaceRequest,
): Promise<WorkspaceResponse> {
  const { data } = await apiClient.post<WorkspaceResponse>('/api/v1/workspaces', payload)
  return data
}

export async function updateWorkspace(
  workspaceId: UUID,
  payload: UpdateWorkspaceRequest,
): Promise<WorkspaceResponse> {
  const { data } = await apiClient.patch<WorkspaceResponse>(
    `/api/v1/workspaces/${workspaceId}`,
    payload,
  )
  return data
}
