import { apiClient } from './client'
import type {
  CreateWorkspaceRequest,
  UUID,
  UpdateWorkspaceRequest,
  WorkspaceImportResponse,
  WorkspaceResponse,
} from './types'

export async function listWorkspaces(): Promise<WorkspaceResponse[]> {
  const { data } = await apiClient.get<WorkspaceResponse[]>('/api/v1/workspaces')
  return data
}

export async function createWorkspace(payload: CreateWorkspaceRequest): Promise<WorkspaceResponse> {
  const { data } = await apiClient.post<WorkspaceResponse>('/api/v1/workspaces', payload)
  return data
}

export async function updateWorkspace(
  workspaceId: UUID,
  payload: UpdateWorkspaceRequest,
): Promise<WorkspaceResponse> {
  const { data } = await apiClient.patch<WorkspaceResponse>(`/api/v1/workspaces/${workspaceId}`, payload)
  return data
}

export async function exportWorkspace(workspaceId: UUID) {
  const { data, headers } = await apiClient.get<Blob>(`/api/v1/workspaces/${workspaceId}/export.zip`, {
    responseType: 'blob',
    headers: { Accept: 'application/zip, application/json' },
    timeout: 0,
  })
  return { blob: data, disposition: headers['content-disposition'] as string | undefined }
}

export async function importWorkspaceMarkdown(
  workspaceId: UUID,
  formData: FormData,
  options?: { preview?: boolean },
): Promise<WorkspaceImportResponse> {
  const { data } = await apiClient.post<WorkspaceImportResponse>(
    `/api/v1/workspaces/${workspaceId}/import/markdown`,
    formData,
    {
      params: { preview: options?.preview ?? false },
      timeout: 0,
    },
  )
  return data
}
