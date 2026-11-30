import { apiClient } from './client'
import type { CreateKnowledgeLinkRequest, KnowledgeLinkResponse, UUID } from './types'

export async function createLink(
  workspaceId: UUID,
  payload: CreateKnowledgeLinkRequest,
): Promise<KnowledgeLinkResponse> {
  const { data } = await apiClient.post<KnowledgeLinkResponse>(
    `/api/v1/workspaces/${workspaceId}/links`,
    payload,
  )
  return data
}

export async function deleteLink(workspaceId: UUID, linkId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/links/${linkId}`)
}
