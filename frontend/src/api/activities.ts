import { apiClient } from './client'
import type { ActivityPageResponse, ListActivitiesParams, UUID } from './types'

export async function listActivities(
  workspaceId: UUID,
  params?: ListActivitiesParams,
): Promise<ActivityPageResponse> {
  const { data } = await apiClient.get<ActivityPageResponse>(
    `/api/v1/workspaces/${workspaceId}/activities`,
    { params },
  )
  return data
}
