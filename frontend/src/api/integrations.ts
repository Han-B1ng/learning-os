import { apiClient } from './client'
import type {
  ArchiveTaskToNotionRequest,
  NotionArchiveResultResponse,
  NotionIntegrationStatusResponse,
  NotionPagePreviewResponse,
  NotionPageSummaryResponse,
  NotionSearchRequest,
  UUID,
  UpsertNotionIntegrationRequest,
} from './types'

export async function getNotionIntegrationStatus(
  workspaceId: UUID,
): Promise<NotionIntegrationStatusResponse> {
  const { data } = await apiClient.get<NotionIntegrationStatusResponse>(
    `/api/v1/workspaces/${workspaceId}/integrations/notion`,
  )
  return data
}

export async function upsertNotionIntegration(
  workspaceId: UUID,
  payload: UpsertNotionIntegrationRequest,
): Promise<NotionIntegrationStatusResponse> {
  const { data } = await apiClient.put<NotionIntegrationStatusResponse>(
    `/api/v1/workspaces/${workspaceId}/integrations/notion`,
    payload,
  )
  return data
}

export async function disconnectNotionIntegration(workspaceId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/integrations/notion`)
}

export async function searchNotionPages(
  workspaceId: UUID,
  payload?: NotionSearchRequest,
): Promise<NotionPageSummaryResponse[]> {
  const { data } = await apiClient.post<NotionPageSummaryResponse[]>(
    `/api/v1/workspaces/${workspaceId}/integrations/notion/search`,
    payload ?? {},
  )
  return data
}

export async function previewNotionResource(
  workspaceId: UUID,
  resourceId: UUID,
): Promise<NotionPagePreviewResponse> {
  const { data } = await apiClient.get<NotionPagePreviewResponse>(
    `/api/v1/workspaces/${workspaceId}/resources/${resourceId}/notion-preview`,
  )
  return data
}

export async function archiveTaskToNotion(
  workspaceId: UUID,
  taskId: UUID,
  payload?: ArchiveTaskToNotionRequest,
): Promise<NotionArchiveResultResponse> {
  const { data } = await apiClient.post<NotionArchiveResultResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/archive-to-notion`,
    payload ?? {},
  )
  return data
}
