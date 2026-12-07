import { apiClient } from './client'
import type {
  ActivityLogResponse,
  ActivityPageResponse,
  CreateCommentRequest,
  ListActivitiesParams,
  UUID,
} from './types'

export type { CreateCommentRequest }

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

export type ActivityEntity = 'task' | 'knowledge_node'

export async function postEntityComment(
  workspaceId: UUID,
  entityType: ActivityEntity,
  entityId: UUID,
  body: string,
): Promise<ActivityLogResponse> {
  const collection = entityType === 'task' ? 'tasks' : 'nodes'
  const payload: CreateCommentRequest = { body }
  const { data } = await apiClient.post<ActivityLogResponse>(
    `/api/v1/workspaces/${workspaceId}/${collection}/${entityId}/comments`,
    payload,
  )
  return data
}
