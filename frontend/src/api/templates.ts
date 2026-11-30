import { apiClient } from './client'
import type { CreateTaskTemplateRequest, TaskTemplateView, UUID } from './types'

export async function listTemplates(workspaceId: UUID): Promise<TaskTemplateView[]> {
  const { data } = await apiClient.get<TaskTemplateView[]>(`/api/v1/workspaces/${workspaceId}/templates`)
  return data
}

export async function createTemplate(
  workspaceId: UUID,
  payload: CreateTaskTemplateRequest,
): Promise<TaskTemplateView> {
  const { data } = await apiClient.post<TaskTemplateView>(
    `/api/v1/workspaces/${workspaceId}/templates`,
    payload,
  )
  return data
}

export async function deleteTemplate(workspaceId: UUID, templateId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/templates/${templateId}`)
}
