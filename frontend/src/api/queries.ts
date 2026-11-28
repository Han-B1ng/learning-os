import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { getWorkspaceGraph } from './graph'
import { fetchHealth } from './health'
import { captureToInbox, listInboxTasks } from './inbox'
import {
  createKnowledgeNode,
  getKnowledgeTree,
  moveKnowledgeNode,
  updateKnowledgeNode,
} from './knowledgeTree'
import {
  createTask,
  listTasks,
  listWorkflowStatuses,
  organizeTask,
  updateTask,
} from './tasks'
import type {
  CreateInboxTaskRequest,
  CreateKnowledgeNodeRequest,
  CreateTaskRequest,
  CreateWorkspaceRequest,
  ListTasksParams,
  MoveKnowledgeNodeRequest,
  OrganizeTaskRequest,
  UpdateKnowledgeNodeRequest,
  UpdateTaskRequest,
  UpdateWorkspaceRequest,
  UUID,
} from './types'
import { createWorkspace, listWorkspaces, updateWorkspace } from './workspaces'

export const queryKeys = {
  health: ['health'] as const,
  workspaces: ['workspaces'] as const,
  tree: (workspaceId: UUID) => ['workspaces', workspaceId, 'tree'] as const,
  graph: (workspaceId: UUID) => ['workspaces', workspaceId, 'graph'] as const,
  inbox: (workspaceId: UUID) => ['workspaces', workspaceId, 'inbox'] as const,
  statuses: (workspaceId: UUID) => ['workspaces', workspaceId, 'statuses'] as const,
  tasks: (workspaceId: UUID, params?: ListTasksParams) =>
    ['workspaces', workspaceId, 'tasks', params ?? {}] as const,
  tasksRoot: (workspaceId: UUID) => ['workspaces', workspaceId, 'tasks'] as const,
}

export function useHealthQuery() {
  return useQuery({
    queryKey: queryKeys.health,
    queryFn: fetchHealth,
    retry: 1,
    staleTime: 30_000,
  })
}

export function useWorkspacesQuery() {
  return useQuery({
    queryKey: queryKeys.workspaces,
    queryFn: listWorkspaces,
    staleTime: 15_000,
  })
}

export function useCreateWorkspaceMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: CreateWorkspaceRequest) => createWorkspace(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.workspaces })
    },
  })
}

export function useUpdateWorkspaceMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: UpdateWorkspaceRequest
    }) => updateWorkspace(workspaceId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.workspaces })
    },
  })
}

export function useKnowledgeTreeQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => queryKeys.tree(toValue(workspaceId) ?? '')),
    queryFn: () => getKnowledgeTree(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: 10_000,
  })
}

export function useWorkspaceGraphQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => queryKeys.graph(toValue(workspaceId) ?? '')),
    queryFn: () => getWorkspaceGraph(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: 10_000,
  })
}

export function useCreateNodeMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: CreateKnowledgeNodeRequest
    }) => createKnowledgeNode(workspaceId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tree(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
    },
  })
}

export function useUpdateNodeMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      nodeId,
      payload,
    }: {
      workspaceId: UUID
      nodeId: UUID
      payload: UpdateKnowledgeNodeRequest
    }) => updateKnowledgeNode(workspaceId, nodeId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tree(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
    },
  })
}

export function useMoveNodeMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      nodeId,
      payload,
    }: {
      workspaceId: UUID
      nodeId: UUID
      payload: MoveKnowledgeNodeRequest
    }) => moveKnowledgeNode(workspaceId, nodeId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tree(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
    },
    onError: (_, { workspaceId }) => {
      // Refresh tree/graph on 409 version/cycle conflicts so optimistic lock versions stay current
      queryClient.invalidateQueries({ queryKey: queryKeys.tree(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
    },
  })
}

export function useInboxQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => queryKeys.inbox(toValue(workspaceId) ?? '')),
    queryFn: () => listInboxTasks(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: 10_000,
  })
}

export function useCaptureInboxMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: CreateInboxTaskRequest
    }) => captureToInbox(workspaceId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.inbox(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.tasksRoot(workspaceId) })
    },
  })
}

export function useWorkflowStatusesQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery({
    queryKey: computed(() => queryKeys.statuses(toValue(workspaceId) ?? '')),
    queryFn: () => listWorkflowStatuses(toValue(workspaceId)!),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: 60_000,
  })
}

export function useTasksQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  params: MaybeRefOrGetter<ListTasksParams | undefined>,
) {
  return useQuery({
    queryKey: computed(() => queryKeys.tasks(toValue(workspaceId) ?? '', toValue(params))),
    queryFn: () => listTasks(toValue(workspaceId)!, toValue(params)),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: 10_000,
  })
}

export function useCreateTaskMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: CreateTaskRequest
    }) => createTask(workspaceId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tasksRoot(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.inbox(workspaceId) })
    },
  })
}

export function useUpdateTaskMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      taskId,
      payload,
    }: {
      workspaceId: UUID
      taskId: UUID
      payload: UpdateTaskRequest
    }) => updateTask(workspaceId, taskId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tasksRoot(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.inbox(workspaceId) })
    },
  })
}

export function useOrganizeTaskMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      taskId,
      payload,
    }: {
      workspaceId: UUID
      taskId: UUID
      payload: OrganizeTaskRequest
    }) => organizeTask(workspaceId, taskId, payload),
    onSuccess: (_, { workspaceId }) => {
      queryClient.invalidateQueries({ queryKey: queryKeys.tasksRoot(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.graph(workspaceId) })
      queryClient.invalidateQueries({ queryKey: queryKeys.inbox(workspaceId) })
    },
  })
}
