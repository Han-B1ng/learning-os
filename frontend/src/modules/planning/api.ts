import { apiClient } from '@/api/client'
import type {
  AttachTasksRequest,
  CreateCycleRequest,
  CreateMilestoneRequest,
  CreateReviewRecordRequest,
  CycleRolloverResponse,
  LearningCycleResponse,
  LearningMilestoneResponse,
  ListReviewsParams,
  PlanningReviewSummaryResponse,
  ReviewRecordResponse,
  RolloverCycleRequest,
  UUID,
  UpdateCycleRequest,
  UpdateMilestoneRequest,
} from '@/api/types'

// ---- Cycles ----

export async function listCycles(workspaceId: UUID): Promise<LearningCycleResponse[]> {
  const { data } = await apiClient.get<LearningCycleResponse[]>(
    `/api/v1/workspaces/${workspaceId}/cycles`,
  )
  return data
}

export async function createCycle(
  workspaceId: UUID,
  payload: CreateCycleRequest,
): Promise<LearningCycleResponse> {
  const { data } = await apiClient.post<LearningCycleResponse>(
    `/api/v1/workspaces/${workspaceId}/cycles`,
    payload,
  )
  return data
}

export async function updateCycle(
  workspaceId: UUID,
  cycleId: UUID,
  payload: UpdateCycleRequest,
): Promise<LearningCycleResponse> {
  const { data } = await apiClient.patch<LearningCycleResponse>(
    `/api/v1/workspaces/${workspaceId}/cycles/${cycleId}`,
    payload,
  )
  return data
}

export async function deleteCycle(workspaceId: UUID, cycleId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/cycles/${cycleId}`)
}

export async function attachCycleTasks(
  workspaceId: UUID,
  cycleId: UUID,
  payload: AttachTasksRequest,
): Promise<LearningCycleResponse> {
  const { data } = await apiClient.post<LearningCycleResponse>(
    `/api/v1/workspaces/${workspaceId}/cycles/${cycleId}/tasks`,
    payload,
  )
  return data
}

export async function detachCycleTask(
  workspaceId: UUID,
  cycleId: UUID,
  taskId: UUID,
): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/cycles/${cycleId}/tasks/${taskId}`)
}

export async function rolloverCycle(
  workspaceId: UUID,
  cycleId: UUID,
  payload: RolloverCycleRequest,
): Promise<CycleRolloverResponse> {
  const { data } = await apiClient.post<CycleRolloverResponse>(
    `/api/v1/workspaces/${workspaceId}/cycles/${cycleId}/rollover`,
    payload,
  )
  return data
}

// ---- Milestones ----

export async function listMilestones(workspaceId: UUID): Promise<LearningMilestoneResponse[]> {
  const { data } = await apiClient.get<LearningMilestoneResponse[]>(
    `/api/v1/workspaces/${workspaceId}/milestones`,
  )
  return data
}

export async function createMilestone(
  workspaceId: UUID,
  payload: CreateMilestoneRequest,
): Promise<LearningMilestoneResponse> {
  const { data } = await apiClient.post<LearningMilestoneResponse>(
    `/api/v1/workspaces/${workspaceId}/milestones`,
    payload,
  )
  return data
}

export async function updateMilestone(
  workspaceId: UUID,
  milestoneId: UUID,
  payload: UpdateMilestoneRequest,
): Promise<LearningMilestoneResponse> {
  const { data } = await apiClient.patch<LearningMilestoneResponse>(
    `/api/v1/workspaces/${workspaceId}/milestones/${milestoneId}`,
    payload,
  )
  return data
}

export async function deleteMilestone(workspaceId: UUID, milestoneId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/milestones/${milestoneId}`)
}

export async function attachMilestoneTasks(
  workspaceId: UUID,
  milestoneId: UUID,
  payload: AttachTasksRequest,
): Promise<LearningMilestoneResponse> {
  const { data } = await apiClient.post<LearningMilestoneResponse>(
    `/api/v1/workspaces/${workspaceId}/milestones/${milestoneId}/tasks`,
    payload,
  )
  return data
}

export async function detachMilestoneTask(
  workspaceId: UUID,
  milestoneId: UUID,
  taskId: UUID,
): Promise<void> {
  await apiClient.delete(
    `/api/v1/workspaces/${workspaceId}/milestones/${milestoneId}/tasks/${taskId}`,
  )
}

// ---- Reviews ----

export async function getReviewSummary(workspaceId: UUID): Promise<PlanningReviewSummaryResponse> {
  const { data } = await apiClient.get<PlanningReviewSummaryResponse>(
    `/api/v1/workspaces/${workspaceId}/planning/review-summary`,
  )
  return data
}

export async function listReviews(
  workspaceId: UUID,
  params?: ListReviewsParams,
): Promise<ReviewRecordResponse[]> {
  const { data } = await apiClient.get<ReviewRecordResponse[]>(
    `/api/v1/workspaces/${workspaceId}/reviews`,
    { params },
  )
  return data
}

export async function createReview(
  workspaceId: UUID,
  payload: CreateReviewRecordRequest,
): Promise<ReviewRecordResponse> {
  const { data } = await apiClient.post<ReviewRecordResponse>(
    `/api/v1/workspaces/${workspaceId}/reviews`,
    payload,
  )
  return data
}

export async function deleteReview(workspaceId: UUID, reviewId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/reviews/${reviewId}`)
}
