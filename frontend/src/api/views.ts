import { apiClient } from './client'
import type {
  CreateSavedViewRequest,
  SavedViewResponse,
  UUID,
  UpdateSavedViewRequest,
} from './types'

export async function listViews(workspaceId: UUID): Promise<SavedViewResponse[]> {
  const { data } = await apiClient.get<SavedViewResponse[]>(`/api/v1/workspaces/${workspaceId}/views`)
  return data
}

export async function createView(
  workspaceId: UUID,
  payload: CreateSavedViewRequest,
): Promise<SavedViewResponse> {
  const { data } = await apiClient.post<SavedViewResponse>(
    `/api/v1/workspaces/${workspaceId}/views`,
    payload,
  )
  return data
}

export async function deleteView(workspaceId: UUID, viewId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/views/${viewId}`)
}

export async function updateView(
  workspaceId: UUID,
  viewId: UUID,
  payload: UpdateSavedViewRequest,
): Promise<SavedViewResponse> {
  const { data } = await apiClient.patch<SavedViewResponse>(
    `/api/v1/workspaces/${workspaceId}/views/${viewId}`,
    payload,
  )
  return data
}
