import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { DEFAULT_READ_STALE_TIME_MS } from '@/api/queries'
import type {
  AttachTasksRequest,
  CreateCycleRequest,
  CreateMilestoneRequest,
  CreateReviewRecordRequest,
  ListReviewsParams,
  RolloverCycleRequest,
  UUID,
  UpdateCycleRequest,
  UpdateMilestoneRequest,
} from '@/api/types'
import {
  attachCycleTasks,
  attachMilestoneTasks,
  createCycle,
  createMilestone,
  createReview,
  deleteCycle,
  deleteMilestone,
  deleteReview,
  detachCycleTask,
  detachMilestoneTask,
  getReviewSummary,
  listCycles,
  listMilestones,
  listReviews,
  rolloverCycle,
  updateCycle,
  updateMilestone,
} from './api'

export const planningQueryKeys = {
  planningRoot: (workspaceId: UUID) => ['workspaces', workspaceId, 'planning'] as const,
  cycles: (workspaceId: UUID) => ['workspaces', workspaceId, 'planning', 'cycles'] as const,
  milestones: (workspaceId: UUID) => ['workspaces', workspaceId, 'planning', 'milestones'] as const,
  reviewSummary: (workspaceId: UUID) => ['workspaces', workspaceId, 'planning', 'review-summary'] as const,
  reviewsRoot: (workspaceId: UUID) => ['workspaces', workspaceId, 'reviews'] as const,
  reviews: (workspaceId: UUID, params?: ListReviewsParams) =>
    ['workspaces', workspaceId, 'reviews', params ?? {}] as const,
}

export function useCyclesQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => planningQueryKeys.cycles(toValue(workspaceId) ?? '')),
    queryFn: () => listCycles(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
    placeholderData: keepPreviousData,
  })
}

export function useMilestonesQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => planningQueryKeys.milestones(toValue(workspaceId) ?? '')),
    queryFn: () => listMilestones(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
    placeholderData: keepPreviousData,
  })
}

export function useReviewSummaryQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => planningQueryKeys.reviewSummary(toValue(workspaceId) ?? '')),
    queryFn: () => getReviewSummary(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
    placeholderData: keepPreviousData,
  })
}

export function useReviewsQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  params?: MaybeRefOrGetter<ListReviewsParams | undefined>,
) {
  return useQuery({
    queryKey: computed(() => planningQueryKeys.reviews(toValue(workspaceId) ?? '', toValue(params))),
    queryFn: () => listReviews(toValue(workspaceId)!, toValue(params)),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
    placeholderData: keepPreviousData,
  })
}

export function useCreateCycleMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, payload }: { workspaceId: UUID; payload: CreateCycleRequest }) =>
      createCycle(workspaceId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useUpdateCycleMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      cycleId,
      payload,
    }: {
      workspaceId: UUID
      cycleId: UUID
      payload: UpdateCycleRequest
    }) => updateCycle(workspaceId, cycleId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useDeleteCycleMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, cycleId }: { workspaceId: UUID; cycleId: UUID }) =>
      deleteCycle(workspaceId, cycleId),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useAttachCycleTasksMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      cycleId,
      payload,
    }: {
      workspaceId: UUID
      cycleId: UUID
      payload: AttachTasksRequest
    }) => attachCycleTasks(workspaceId, cycleId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useDetachCycleTaskMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      cycleId,
      taskId,
    }: {
      workspaceId: UUID
      cycleId: UUID
      taskId: UUID
    }) => detachCycleTask(workspaceId, cycleId, taskId),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useRolloverCycleMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      cycleId,
      payload,
    }: {
      workspaceId: UUID
      cycleId: UUID
      payload: RolloverCycleRequest
    }) => rolloverCycle(workspaceId, cycleId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useCreateMilestoneMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, payload }: { workspaceId: UUID; payload: CreateMilestoneRequest }) =>
      createMilestone(workspaceId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useUpdateMilestoneMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      milestoneId,
      payload,
    }: {
      workspaceId: UUID
      milestoneId: UUID
      payload: UpdateMilestoneRequest
    }) => updateMilestone(workspaceId, milestoneId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useDeleteMilestoneMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, milestoneId }: { workspaceId: UUID; milestoneId: UUID }) =>
      deleteMilestone(workspaceId, milestoneId),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useAttachMilestoneTasksMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      milestoneId,
      payload,
    }: {
      workspaceId: UUID
      milestoneId: UUID
      payload: AttachTasksRequest
    }) => attachMilestoneTasks(workspaceId, milestoneId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useDetachMilestoneTaskMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      milestoneId,
      taskId,
    }: {
      workspaceId: UUID
      milestoneId: UUID
      taskId: UUID
    }) => detachMilestoneTask(workspaceId, milestoneId, taskId),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.planningRoot(vars.workspaceId) })
    },
  })
}

export function useCreateReviewMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: CreateReviewRecordRequest
    }) => createReview(workspaceId, payload),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.reviewsRoot(vars.workspaceId) })
      void qc.invalidateQueries({ queryKey: planningQueryKeys.reviewSummary(vars.workspaceId) })
    },
  })
}

export function useDeleteReviewMutation() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, reviewId }: { workspaceId: UUID; reviewId: UUID }) =>
      deleteReview(workspaceId, reviewId),
    onSuccess: (_data, vars) => {
      void qc.invalidateQueries({ queryKey: planningQueryKeys.reviewsRoot(vars.workspaceId) })
      void qc.invalidateQueries({ queryKey: planningQueryKeys.reviewSummary(vars.workspaceId) })
    },
  })
}
