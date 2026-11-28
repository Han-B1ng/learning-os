import { apiClient } from './client'
import type {
  CreateTaskRequest,
  ListTasksParams,
  OrganizeTaskRequest,
  TaskDetailResponse,
  TaskResponse,
  UpdateTaskRequest,
  UUID,
  WorkflowStatusResponse,
} from './types'

export async function listWorkflowStatuses(
  workspaceId: UUID,
): Promise<WorkflowStatusResponse[]> {
  const { data } = await apiClient.get<WorkflowStatusResponse[]>(
    `/api/v1/workspaces/${workspaceId}/statuses`,
  )
  return data
}

export async function listTasks(
  workspaceId: UUID,
  params?: ListTasksParams,
): Promise<TaskResponse[]> {
  const { data } = await apiClient.get<TaskResponse[]>(
    `/api/v1/workspaces/${workspaceId}/tasks`,
    { params },
  )
  return data
}

export async function getTaskDetail(
  workspaceId: UUID,
  taskId: UUID,
): Promise<TaskDetailResponse> {
  const { data } = await apiClient.get<TaskDetailResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}`,
  )
  return data
}

export async function createTask(
  workspaceId: UUID,
  payload: CreateTaskRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks`,
    payload,
  )
  return data
}

export async function updateTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: UpdateTaskRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.patch<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}`,
    payload,
  )
  return data
}

export async function organizeTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: OrganizeTaskRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/organize`,
    payload,
  )
  return data
}
