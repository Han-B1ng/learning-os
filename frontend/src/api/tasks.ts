import { apiClient } from './client'
import type {
  AddTaskDependencyRequest,
  CreateTaskFromTemplateRequest,
  CreateTaskRequest,
  LinkTaskNodeRequest,
  ListTasksParams,
  OrganizeTaskRequest,
  RestoreTaskRequest,
  TaskDetailResponse,
  TaskLinkedNodeResponse,
  TaskResponse,
  TaskVersionRequest,
  UUID,
  UpdateTaskRequest,
  WorkflowStatusResponse,
} from './types'

export async function listWorkflowStatuses(workspaceId: UUID): Promise<WorkflowStatusResponse[]> {
  const { data } = await apiClient.get<WorkflowStatusResponse[]>(
    `/api/v1/workspaces/${workspaceId}/statuses`,
  )
  return data
}

export async function listTasks(workspaceId: UUID, params?: ListTasksParams): Promise<TaskResponse[]> {
  const { data } = await apiClient.get<TaskResponse[]>(
    `/api/v1/workspaces/${workspaceId}/tasks`,
    { params },
  )
  return data
}

export async function createTask(workspaceId: UUID, payload: CreateTaskRequest): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(`/api/v1/workspaces/${workspaceId}/tasks`, payload)
  return data
}

export async function createTaskFromTemplate(
  workspaceId: UUID,
  payload: CreateTaskFromTemplateRequest,
): Promise<TaskDetailResponse> {
  const { data } = await apiClient.post<TaskDetailResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/from-template`,
    payload,
  )
  return data
}

export async function permanentlyDeleteTask(workspaceId: UUID, taskId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/tasks/${taskId}`)
}

export async function getTaskDetail(workspaceId: UUID, taskId: UUID): Promise<TaskDetailResponse> {
  const { data } = await apiClient.get<TaskDetailResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}`,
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

export async function archiveTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: TaskVersionRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/archive`,
    payload,
  )
  return data
}

export async function addDependency(
  workspaceId: UUID,
  taskId: UUID,
  payload: AddTaskDependencyRequest,
): Promise<TaskDetailResponse> {
  const { data } = await apiClient.post<TaskDetailResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/dependencies`,
    payload,
  )
  return data
}

export async function removeDependency(
  workspaceId: UUID,
  taskId: UUID,
  blockerTaskId: UUID,
): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/tasks/${taskId}/dependencies/${blockerTaskId}`)
}

export async function addLinkedNode(
  workspaceId: UUID,
  taskId: UUID,
  payload: LinkTaskNodeRequest,
): Promise<TaskLinkedNodeResponse> {
  const { data } = await apiClient.post<TaskLinkedNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/links`,
    payload,
  )
  return data
}

export async function removeLinkedNode(workspaceId: UUID, taskId: UUID, nodeId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/tasks/${taskId}/links/${nodeId}`)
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

export async function restoreTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: RestoreTaskRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/restore`,
    payload,
  )
  return data
}

export async function trashTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: TaskVersionRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/trash`,
    payload,
  )
  return data
}

export async function unarchiveTask(
  workspaceId: UUID,
  taskId: UUID,
  payload: TaskVersionRequest,
): Promise<TaskResponse> {
  const { data } = await apiClient.post<TaskResponse>(
    `/api/v1/workspaces/${workspaceId}/tasks/${taskId}/unarchive`,
    payload,
  )
  return data
}
