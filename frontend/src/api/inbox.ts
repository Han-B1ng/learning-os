import { apiClient } from './client'
import type { CreateInboxTaskRequest, InboxTaskResponse, ListInboxParams, UUID } from './types'

export async function listInboxTasks(
  workspaceId: UUID,
  params?: ListInboxParams,
): Promise<InboxTaskResponse[]> {
  const { data } = await apiClient.get<InboxTaskResponse[]>(
    `/api/v1/workspaces/${workspaceId}/inbox`,
    { params },
  )
  return data
}

export async function captureToInbox(
  workspaceId: UUID,
  payload: CreateInboxTaskRequest,
): Promise<InboxTaskResponse> {
  const { data } = await apiClient.post<InboxTaskResponse>(
    `/api/v1/workspaces/${workspaceId}/inbox`,
    payload,
  )
  return data
}
