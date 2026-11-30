import { apiClient } from './client'
import type {
  CreateExternalResourceRequest,
  ExternalResourceResponse,
  ListResourcesParams,
  UUID,
} from './types'

export async function listResources(
  workspaceId: UUID,
  params?: ListResourcesParams,
): Promise<ExternalResourceResponse[]> {
  const { data } = await apiClient.get<ExternalResourceResponse[]>(
    `/api/v1/workspaces/${workspaceId}/resources`,
    { params },
  )
  return data
}

export async function createResource(
  workspaceId: UUID,
  payload: CreateExternalResourceRequest,
): Promise<ExternalResourceResponse> {
  const { data } = await apiClient.post<ExternalResourceResponse>(
    `/api/v1/workspaces/${workspaceId}/resources`,
    payload,
  )
  return data
}

export async function deleteResource(workspaceId: UUID, resourceId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/resources/${resourceId}`)
}
