import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import {
  keepPreviousData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
  type InfiniteData,
} from '@tanstack/vue-query'
import { listCycles, listMilestones, listReviews } from '@/modules/planning/api'
import { todayIsoDate } from '@/modules/planning/timelineUtils'
import { listActivities, postEntityComment, type ActivityEntity } from './activities'
import { createConnection, listConnections, revokeConnection } from './aiConnections'
import { createLink, deleteLink } from './links'
import { createResource, deleteResource, listResources } from './resources'
import { createTemplate, deleteTemplate, listTemplates } from './templates'
import { listTeamMembers, listTeams, listWorkspaceGroups, listWorkspaceMembers } from './collaboration'
import { getWorkspaceTrash } from './trash'
import { createView, deleteView, listViews, updateView } from './views'
import { getWorkspaceGraph } from './graph'
import { fetchHealth } from './health'
import { captureToInbox, listInboxTasks } from './inbox'
import {
  archiveNode,
  createKnowledgeNode,
  getBacklinks,
  getLocalGraph,
  listNodeLinks,
  permanentlyDeleteNode,
  restoreNode,
  trashNode,
  unarchiveNode,
  type LocalGraphParams,
  getKnowledgeTree,
  moveKnowledgeNode,
  updateKnowledgeNode,
} from './knowledgeTree'
import {
  addDependency,
  addLinkedNode,
  archiveTask,
  createNodeWorkflowOverride,
  createTask,
  createTaskFromTemplate,
  deleteNodeWorkflowOverride,
  getEffectiveNodeWorkflow,
  getTaskDetail,
  permanentlyDeleteTask,
  removeDependency,
  removeLinkedNode,
  restoreTask,
  trashTask,
  unarchiveTask,
  listTasks,
  listWorkflowStatuses,
  organizeTask,
  updateTask,
  updateWorkflowStatus,
} from './tasks'
import {
  archiveTaskToNotion,
  disconnectNotionIntegration,
  getNotionIntegrationStatus,
  upsertNotionIntegration,
} from './integrations'
import type {
  ActivityLogResponse,
  ActivityPageResponse,
  ArchiveTaskToNotionRequest,
  BootstrapResponse,
  CreateInboxTaskRequest,
  CreateKnowledgeNodeRequest,
  CreateNodeWorkflowOverrideRequest,
  CreateTaskRequest,
  CreateWorkspaceRequest,
  InboxTaskResponse,
  ListActivitiesParams,
  ListInboxParams,
  ListResourcesParams,
  ListTasksParams,
  MoveKnowledgeNodeRequest,
  OrganizeTaskRequest,
  UpdateKnowledgeNodeRequest,
  UpdateTaskRequest,
  UpdateWorkflowStatusRequest,
  UpdateWorkspaceRequest,
  UpsertNotionIntegrationRequest,
  UUID,
} from './types'
import { createWorkspace, listWorkspaces, updateWorkspace } from './workspaces'
import { updateInboxSnooze } from './snoozeCache'
import {
  applyOptimisticTaskUpdate,
  rollbackOptimisticTaskUpdate,
  syncConfirmedTaskUpdate,
} from './taskOptimistic'

export const queryKeys = {
  health: ['health'] as const,
  workspaces: ['workspaces'] as const,
  tree: (workspaceId: UUID, includeArchived = false) =>
    ['workspaces', workspaceId, 'tree', { includeArchived }] as const,
  graph: (workspaceId: UUID, includeArchived = false) =>
    ['workspaces', workspaceId, 'graph', { includeArchived }] as const,
  inboxRoot: (workspaceId: UUID) => ['workspaces', workspaceId, 'inbox'] as const,
  inbox: (workspaceId: UUID, params: ListInboxParams = {}) =>
    ['workspaces', workspaceId, 'inbox', params] as const,
  statuses: (workspaceId: UUID) => ['workspaces', workspaceId, 'statuses'] as const,
  tasks: (workspaceId: UUID, params?: ListTasksParams) =>
    ['workspaces', workspaceId, 'tasks', params ?? {}] as const,
}

export const DEFAULT_READ_STALE_TIME_MS = 120_000

export function hydrateBootstrapCache(
  queryClient: ReturnType<typeof useQueryClient>,
  payload: BootstrapResponse,
) {
  queryClient.setQueryData(queryKeys.workspaces, payload.workspaces)
  const wsId = payload.activeWorkspaceId
  const data = payload.bootstrapData
  if (!wsId || !data) return

  queryClient.setQueryData(queryKeys.tree(wsId, false), data.tree)
  queryClient.setQueryData(queryKeys.inbox(wsId, {}), data.inbox)
  queryClient.setQueryData(['workspaces', wsId, 'views', null] as const, data.views)
  queryClient.setQueryData([...queryKeys.statuses(wsId), 'all'] as const, data.statuses)
  queryClient.setQueryData(
    queryKeys.statuses(wsId),
    data.statuses.filter((status) => status.scopeNodeId === null),
  )
  if (Array.isArray(data.tasks)) {
    queryClient.setQueryData(queryKeys.tasks(wsId, { includeInbox: false }), data.tasks)
  }
  if (Array.isArray(data.cycles)) {
    queryClient.setQueryData(['workspaces', wsId, 'planning', 'cycles'] as const, data.cycles)
  }
}

export function prefetchRouteData(
  queryClient: ReturnType<typeof useQueryClient>,
  routeName: string,
  workspaceId: UUID | null | undefined,
) {
  if (!workspaceId) return
  if (routeName === 'my-tasks' || routeName === 'saved-view') {
    void queryClient.prefetchQuery({
      queryKey: queryKeys.tasks(workspaceId, { includeInbox: false }),
      queryFn: () => listTasks(workspaceId, { includeInbox: false }),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    void queryClient.prefetchQuery({
      queryKey: queryKeys.graph(workspaceId, false),
      queryFn: () => getWorkspaceGraph(workspaceId, { includeArchived: false }),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  } else if (routeName === 'dashboard') {
    void queryClient.prefetchQuery({
      queryKey: queryKeys.tasks(workspaceId, { includeInbox: false }),
      queryFn: () => listTasks(workspaceId, { includeInbox: false }),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    void queryClient.prefetchQuery({
      queryKey: queryKeys.graph(workspaceId, false),
      queryFn: () => getWorkspaceGraph(workspaceId, { includeArchived: false }),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'planning', 'cycles'] as const,
      queryFn: () => listCycles(workspaceId),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    const dueParams = { dueBefore: todayIsoDate(), limit: 50 }
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'reviews', dueParams] as const,
      queryFn: () => listReviews(workspaceId, dueParams),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  } else if (routeName === 'planning') {
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'planning', 'cycles'] as const,
      queryFn: () => listCycles(workspaceId),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'planning', 'milestones'] as const,
      queryFn: () => listMilestones(workspaceId),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'reviews', {}] as const,
      queryFn: () => listReviews(workspaceId, {}),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  } else if (routeName === 'trash') {
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'trash', null] as const,
      queryFn: () => getWorkspaceTrash(workspaceId),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  } else if (routeName === 'activity') {
    void queryClient.prefetchQuery({
      queryKey: ['workspaces', workspaceId, 'activities', {}] as const,
      queryFn: () => listActivities(workspaceId, {}),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  } else if (routeName === 'graph') {
    void queryClient.prefetchQuery({
      queryKey: queryKeys.graph(workspaceId, false),
      queryFn: () => getWorkspaceGraph(workspaceId, { includeArchived: false }),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    })
  }
}

export function prefetchNodeData(
  queryClient: ReturnType<typeof useQueryClient>,
  workspaceId: UUID | null | undefined,
  nodeId: UUID | null | undefined,
  hasChildren = false,
) {
  if (!workspaceId || !nodeId) return
  void queryClient.prefetchQuery({
    queryKey: ['workspaces', workspaceId, 'effective-workflow', nodeId] as const,
    queryFn: () => getEffectiveNodeWorkflow(workspaceId, nodeId),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
  void queryClient.prefetchQuery({
    queryKey: queryKeys.tasks(workspaceId, {
      nodeId,
      includeSubtree: hasChildren,
      includeSnoozed: false,
    }),
    queryFn: () =>
      listTasks(workspaceId, {
        nodeId,
        includeSubtree: hasChildren,
        includeSnoozed: false,
      }),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
  void queryClient.prefetchQuery({
    queryKey: ['workspaces', workspaceId, 'backlinks', nodeId] as const,
    queryFn: () => getBacklinks(workspaceId, nodeId),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
  void queryClient.prefetchQuery({
    queryKey: ['workspaces', workspaceId, 'node-links', nodeId] as const,
    queryFn: () => listNodeLinks(workspaceId, nodeId),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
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
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
}

export function useTeamsQuery() {
  return useQuery({ queryKey: ['teams'], queryFn: listTeams })
}

export function useWorkspaceGroupsQuery() {
  return useQuery({ queryKey: ['workspace-groups'], queryFn: listWorkspaceGroups })
}

export function useTeamMembersQuery(id: MaybeRefOrGetter<UUID | null>) {
  return useQuery({
    queryKey: computed(() => ['teams', toValue(id), 'members'] as const),
    queryFn: ({ queryKey }) => listTeamMembers(queryKey[1]!),
    enabled: computed(() => Boolean(toValue(id))),
  })
}

export function useWorkspaceMembersQuery(id: WorkspaceId) {
  return useWorkspaceQuery(id, 'members', listWorkspaceMembers, null)
}

export function useCreateWorkspaceMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload: CreateWorkspaceRequest) => createWorkspace(payload),
    onSuccess: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: queryKeys.workspaces, exact: true }),
      queryClient.invalidateQueries({ queryKey: ['teams'] }),
    ]),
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
    onSettled: () => queryClient.invalidateQueries({ queryKey: queryKeys.workspaces, exact: true }),
  })
}

export function useKnowledgeTreeQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  options: MaybeRefOrGetter<{ includeArchived?: boolean }> = {},
) {
  return useQuery(computed(() => {
    const id = toValue(workspaceId) ?? ''
    const includeArchived = Boolean(toValue(options)?.includeArchived)
    return {
      queryKey: queryKeys.tree(id, includeArchived),
      queryFn: () => getKnowledgeTree(id, { includeArchived }),
      enabled: Boolean(id),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
}

export function useWorkspaceGraphQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  options: MaybeRefOrGetter<{ includeArchived?: boolean }> = {},
) {
  return useQuery(computed(() => {
    const id = toValue(workspaceId) ?? ''
    const includeArchived = Boolean(toValue(options)?.includeArchived)
    return {
      queryKey: queryKeys.graph(id, includeArchived),
      queryFn: () => getWorkspaceGraph(id, { includeArchived }),
      enabled: Boolean(id),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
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
    onSuccess: (_, { workspaceId }) => refreshNodeQueries(queryClient, workspaceId),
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
    onSettled: (_, __, { workspaceId }) => refreshNodeQueries(queryClient, workspaceId),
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
    onSettled: (_, __, { workspaceId }) => refreshNodeQueries(queryClient, workspaceId),
  })
}

export function useInboxQuery(
  workspaceId: WorkspaceId,
  params: MaybeRefOrGetter<ListInboxParams> = {},
) {
  return useQuery(computed(() => {
    const id = toValue(workspaceId) ?? ''
    const filters = toValue(params)
    return {
      queryKey: queryKeys.inbox(id, filters),
      queryFn: () => listInboxTasks(id, filters),
      enabled: Boolean(id),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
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
    onSuccess: (_, { workspaceId }) => refreshTaskQueries(queryClient, workspaceId),
  })
}

export function useWorkflowStatusesQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  includeAllScopes = false,
) {
  return useQuery({
    queryKey: computed(() =>
      includeAllScopes
        ? ([...queryKeys.statuses(toValue(workspaceId) ?? ''), 'all'] as const)
        : queryKeys.statuses(toValue(workspaceId) ?? ''),
    ),
    queryFn: () => listWorkflowStatuses(toValue(workspaceId) ?? '', includeAllScopes),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
  })
}

export function useAllWorkflowStatusesQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useWorkflowStatusesQuery(workspaceId, true)
}

export function useEffectiveNodeWorkflowQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  nodeId: MaybeRefOrGetter<UUID | null | undefined>,
) {
  return useQuery(computed(() => {
    const ws = toValue(workspaceId) ?? ''
    const node = toValue(nodeId) ?? ''
    return {
      queryKey: ['workspaces', ws, 'effective-workflow', node] as const,
      queryFn: () => getEffectiveNodeWorkflow(ws, node),
      enabled: Boolean(ws && node),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
      placeholderData: keepPreviousData,
    }
  }))
}

export function useCreateNodeWorkflowOverrideMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      nodeId,
      payload,
    }: {
      workspaceId: UUID
      nodeId: UUID
      payload?: CreateNodeWorkflowOverrideRequest
    }) => createNodeWorkflowOverride(workspaceId, nodeId, payload),
    onSettled: (_, __, { workspaceId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'statuses'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'effective-workflow'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'tasks'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'task-detail'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'graph'] }),
      ]),
  })
}

export function useUpdateWorkflowStatusMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      statusId,
      payload,
    }: {
      workspaceId: UUID
      statusId: UUID
      payload: UpdateWorkflowStatusRequest
    }) => updateWorkflowStatus(workspaceId, statusId, payload),
    onSettled: (_, __, { workspaceId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'statuses'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'effective-workflow'] }),
      ]),
  })
}

export function useDeleteNodeWorkflowOverrideMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, nodeId }: { workspaceId: UUID; nodeId: UUID }) =>
      deleteNodeWorkflowOverride(workspaceId, nodeId),
    onSettled: (_, __, { workspaceId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'statuses'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'effective-workflow'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'tasks'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'task-detail'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'graph'] }),
      ]),
  })
}

export function useNodeTemplatesQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  nodeId: MaybeRefOrGetter<UUID | null | undefined>,
) {
  return useQuery(computed(() => {
    const ws = toValue(workspaceId) ?? ''
    const node = toValue(nodeId) ?? null
    return {
      queryKey: ['workspaces', ws, 'templates', { nodeId: node }] as const,
      queryFn: () => listTemplates(ws, node),
      enabled: Boolean(ws),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
}

export function useNotionIntegrationStatusQuery(workspaceId: MaybeRefOrGetter<UUID | null | undefined>) {
  return useQuery(computed(() => {
    const ws = toValue(workspaceId) ?? ''
    return {
      queryKey: ['workspaces', ws, 'integrations', 'notion'] as const,
      queryFn: () => getNotionIntegrationStatus(ws),
      enabled: Boolean(ws),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
}

export function useUpsertNotionIntegrationMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      payload,
    }: {
      workspaceId: UUID
      payload: UpsertNotionIntegrationRequest
    }) => upsertNotionIntegration(workspaceId, payload),
    onSettled: (_, __, { workspaceId }) =>
      queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'integrations', 'notion'] }),
  })
}

export function useDisconnectNotionIntegrationMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (workspaceId: UUID) => disconnectNotionIntegration(workspaceId),
    onSettled: (_, __, workspaceId) =>
      queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'integrations', 'notion'] }),
  })
}

export function useArchiveTaskToNotionMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({
      workspaceId,
      taskId,
      payload,
    }: {
      workspaceId: UUID
      taskId: UUID
      payload?: ArchiveTaskToNotionRequest
    }) => archiveTaskToNotion(workspaceId, taskId, payload),
    onSettled: (_, __, { workspaceId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'resources'] }),
        queryClient.invalidateQueries({ queryKey: ['workspaces', workspaceId, 'activities'] }),
      ]),
  })
}

export function useTasksQuery(
  workspaceId: MaybeRefOrGetter<UUID | null | undefined>,
  params: MaybeRefOrGetter<ListTasksParams | undefined>,
) {
  return useQuery({
    queryKey: computed(() => queryKeys.tasks(toValue(workspaceId) ?? '', toValue(params))),
    queryFn: ({ queryKey }) => listTasks(queryKey[1], queryKey[3]),
    enabled: computed(() => Boolean(toValue(workspaceId))),
    staleTime: DEFAULT_READ_STALE_TIME_MS,
    placeholderData: keepPreviousData,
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
    onSettled: (_, __, { workspaceId }) => refreshTaskQueries(queryClient, workspaceId),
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
    async onMutate({ workspaceId, taskId, payload }) {
      await Promise.all([
        queryClient.cancelQueries({ queryKey: ['workspaces', workspaceId, 'tasks'] }),
        queryClient.cancelQueries({ queryKey: ['workspaces', workspaceId, 'task-detail'] }),
      ])
      return applyOptimisticTaskUpdate(queryClient, workspaceId, taskId, payload)
    },
    onSuccess(confirmed, { workspaceId }) {
      syncConfirmedTaskUpdate(queryClient, workspaceId, confirmed)
    },
    onError(_error, _variables, snapshots) {
      rollbackOptimisticTaskUpdate(queryClient, snapshots)
    },
    onSettled: (_, __, { workspaceId }) => refreshTaskQueries(queryClient, workspaceId),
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
    onSettled: (_, __, { workspaceId }) => refreshTaskQueries(queryClient, workspaceId),
  })
}

type WorkspaceId = MaybeRefOrGetter<UUID | null | undefined>

function useWorkspaceQuery<Params, Data>(
  workspaceId: WorkspaceId,
  resource: string,
  load: (id: UUID, params: Params) => Promise<Data>,
  params: MaybeRefOrGetter<Params>,
  available: MaybeRefOrGetter<boolean> = true,
  keepPrevious = true,
) {
  return useQuery(computed(() => {
    const id = toValue(workspaceId) ?? ''
    const values = toValue(params)
    return {
      queryKey: ['workspaces', id, resource, values] as const,
      queryFn: () => load(id, values),
      enabled: Boolean(id) && toValue(available),
      staleTime: DEFAULT_READ_STALE_TIME_MS,
      ...(keepPrevious ? { placeholderData: keepPreviousData } : {}),
    }
  }))
}

function refreshResources(client: ReturnType<typeof useQueryClient>, id: UUID, resources: string[]) {
  return Promise.all(resources.map((resource) =>
    client.invalidateQueries({ queryKey: ['workspaces', id, resource] }),
  ))
}

const taskResources = ['tasks', 'task-detail', 'graph', 'inbox', 'activities', 'trash', 'backlinks', 'local-graph']
const nodeResources = ['tree', 'node-links', 'resources', ...taskResources]

function refreshTaskQueries(client: ReturnType<typeof useQueryClient>, id: UUID) {
  return refreshResources(client, id, taskResources)
}

function refreshNodeQueries(client: ReturnType<typeof useQueryClient>, id: UUID) {
  return refreshResources(client, id, nodeResources)
}

function useWorkspaceMutation<Args extends unknown[], Data>(
  write: (id: UUID, ...args: Args) => Promise<Data>,
  resources: string[],
) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ workspaceId, args }: { workspaceId: UUID; args: Args }) => write(workspaceId, ...args),
    onSettled: (_, __, { workspaceId }) => refreshResources(client, workspaceId, resources),
  })
}

export function useSnoozeInboxMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ task, until }: { task: InboxTaskResponse; until: string | null }) =>
      updateTask(task.workspaceId, task.id, {
        version: task.version,
        ...(until ? { snoozedUntil: until } : { clearSnooze: true }),
      }),
    async onMutate({ task, until }) {
      const search = { queryKey: queryKeys.inboxRoot(task.workspaceId) }
      await client.cancelQueries(search)
      const snapshots = client.getQueriesData<InboxTaskResponse[]>(search)
      for (const [key, rows] of snapshots) {
        if (rows) {
          const filters = key[3] as ListInboxParams
          client.setQueryData(key, updateInboxSnooze(rows, { ...task, snoozedUntil: until }, filters))
        }
      }
      return snapshots
    },
    onError(_, { task }, snapshots) {
      for (const [key, rows] of snapshots ?? []) {
        if (!rows) continue
        client.setQueryData<InboxTaskResponse[]>(key, (current) => {
          if (!current) return rows
          const previous = rows.find((item) => item.id === task.id)
          return previous
            ? updateInboxSnooze(current, previous, key[3] as ListInboxParams)
            : current.filter((item) => item.id !== task.id)
        })
      }
    },
    onSettled: (_, __, { task }) => refreshTaskQueries(client, task.workspaceId),
  })
}

export function useViewsQuery(id: WorkspaceId) {
  return useWorkspaceQuery(id, 'views', listViews, null)
}

export function useTemplatesQuery(id: WorkspaceId) {
  return useWorkspaceQuery(id, 'templates', listTemplates, null)
}

export function useActivitiesQuery(id: WorkspaceId, params: MaybeRefOrGetter<ListActivitiesParams> = {}) {
  return useWorkspaceQuery(id, 'activities', listActivities, params)
}

export function useResourcesQuery(id: WorkspaceId, params: MaybeRefOrGetter<ListResourcesParams> = {}) {
  return useWorkspaceQuery(id, 'resources', listResources, params)
}

export function useTrashQuery(id: WorkspaceId) {
  return useWorkspaceQuery(id, 'trash', getWorkspaceTrash, null)
}

function useNodeQuery<Data>(
  id: WorkspaceId,
  nodeId: WorkspaceId,
  resource: string,
  load: (id: UUID, nodeId: UUID) => Promise<Data>,
  keepPrevious = true,
) {
  return useWorkspaceQuery(
    id,
    resource,
    load,
    () => toValue(nodeId) ?? '',
    () => Boolean(toValue(nodeId)),
    keepPrevious,
  )
}

export function useTaskDetailQuery(id: WorkspaceId, taskId: WorkspaceId) {
  return useNodeQuery(id, taskId, 'task-detail', getTaskDetail, false)
}

export function useBacklinksQuery(id: WorkspaceId, nodeId: WorkspaceId) {
  return useNodeQuery(id, nodeId, 'backlinks', getBacklinks)
}

export function useNodeLinksQuery(id: WorkspaceId, nodeId: WorkspaceId) {
  return useNodeQuery(id, nodeId, 'node-links', listNodeLinks)
}

export function useLocalGraphQuery(
  id: WorkspaceId,
  nodeId: WorkspaceId,
  params: MaybeRefOrGetter<LocalGraphParams> = {},
) {
  return useWorkspaceQuery(
    id,
    'local-graph',
    (ws, { node, options }) => getLocalGraph(ws, node, options),
    () => ({ node: toValue(nodeId) ?? '', options: toValue(params) }),
    () => Boolean(toValue(nodeId)),
  )
}

export const useArchiveNodeMutation = () => useWorkspaceMutation(archiveNode, nodeResources)
export const useUnarchiveNodeMutation = () => useWorkspaceMutation(unarchiveNode, nodeResources)
export const useTrashNodeMutation = () => useWorkspaceMutation(trashNode, nodeResources)
export const useRestoreNodeMutation = () => useWorkspaceMutation(restoreNode, nodeResources)
export const usePermanentlyDeleteNodeMutation = () => useWorkspaceMutation(permanentlyDeleteNode, nodeResources)
export const useCreateLinkMutation = () => useWorkspaceMutation(createLink, nodeResources)
export const useDeleteLinkMutation = () => useWorkspaceMutation(deleteLink, nodeResources)

export const useCreateTaskFromTemplateMutation = () => useWorkspaceMutation(createTaskFromTemplate, taskResources)
export const useArchiveTaskMutation = () => useWorkspaceMutation(archiveTask, taskResources)
export const useUnarchiveTaskMutation = () => useWorkspaceMutation(unarchiveTask, taskResources)
export const useTrashTaskMutation = () => useWorkspaceMutation(trashTask, taskResources)
export const useRestoreTaskMutation = () => useWorkspaceMutation(restoreTask, taskResources)
export const usePermanentlyDeleteTaskMutation = () => useWorkspaceMutation(permanentlyDeleteTask, [...taskResources, 'resources'])
export const useAddTaskDependencyMutation = () => useWorkspaceMutation(addDependency, taskResources)
export const useRemoveTaskDependencyMutation = () => useWorkspaceMutation(removeDependency, taskResources)
export const useAddTaskLinkedNodeMutation = () => useWorkspaceMutation(addLinkedNode, taskResources)
export const useRemoveTaskLinkedNodeMutation = () => useWorkspaceMutation(removeLinkedNode, taskResources)

export const useCreateViewMutation = () => useWorkspaceMutation(createView, ['views', 'activities'])
export const useUpdateViewMutation = () => useWorkspaceMutation(updateView, ['views', 'activities'])
export const useDeleteViewMutation = () => useWorkspaceMutation(deleteView, ['views', 'activities'])
export const useCreateTemplateMutation = () => useWorkspaceMutation(createTemplate, ['templates', 'activities'])
export const useDeleteTemplateMutation = () => useWorkspaceMutation(deleteTemplate, ['templates', 'activities'])
export const useCreateResourceMutation = () => useWorkspaceMutation(createResource, ['resources', 'activities'])
export const useDeleteResourceMutation = () => useWorkspaceMutation(deleteResource, ['resources', 'activities'])

const aiConnectionsKey = ['ai-connections'] as const

export function useAiConnectionsQuery() {
  return useQuery({ queryKey: aiConnectionsKey, queryFn: listConnections })
}

export function useCreateAiConnectionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: createConnection,
    gcTime: 0,
    onSuccess: () => client.invalidateQueries({ queryKey: aiConnectionsKey }),
  })
}

export function useRevokeAiConnectionMutation() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: revokeConnection,
    onSettled: () => client.invalidateQueries({ queryKey: aiConnectionsKey }),
  })
}

const entityActivityKey = (workspaceId: UUID, kind: ActivityEntity, entityId: UUID) =>
  ['workspaces', workspaceId, 'activities', 'entity', kind, entityId] as const

export function useEntityActivitiesQuery(workspaceId: WorkspaceId, kind: ActivityEntity, id: WorkspaceId) {
  return useInfiniteQuery(computed(() => {
    const workspace = toValue(workspaceId) ?? ''
    const entity = toValue(id) ?? ''
    return {
      queryKey: entityActivityKey(workspace, kind, entity),
      enabled: Boolean(workspace && entity),
      initialPageParam: undefined as string | undefined,
      queryFn: async ({ pageParam }: { pageParam: string | undefined }) => {
        const page = await listActivities(workspace, { entityType: kind, entityId: entity, limit: 30, cursor: pageParam })
        // Older servers may ignore the entity parameters.
        return { ...page, items: page.items.filter((event) => event.entityType === kind && event.entityId === entity) }
      },
      getNextPageParam: (page: ActivityPageResponse) => page.hasMore ? page.nextCursor ?? undefined : undefined,
      retry: false,
      staleTime: DEFAULT_READ_STALE_TIME_MS,
    }
  }))
}

export function useEntityCommentMutation() {
  const client = useQueryClient()
  type Input = { workspaceId: UUID; kind: ActivityEntity; id: UUID; body: string }
  type Cache = InfiniteData<ActivityPageResponse, string | undefined>
  function edit(input: Input, transform: (items: ActivityLogResponse[]) => ActivityLogResponse[]) {
    client.setQueryData<Cache>(entityActivityKey(input.workspaceId, input.kind, input.id), (old) => {
      const [first = { items: [], hasMore: false, nextCursor: null }, ...rest] = old?.pages ?? []
      return { pages: [{ ...first, items: transform(first.items) }, ...rest], pageParams: old?.pageParams ?? [undefined] }
    })
  }
  const mutationKey = ['entity-comment']
  return useMutation({
    mutationKey,
    mutationFn: ({ workspaceId, kind, id, body }: Input) => postEntityComment(workspaceId, kind, id, body),
    onMutate: async (input) => {
      await client.cancelQueries({ queryKey: entityActivityKey(input.workspaceId, input.kind, input.id) })
      const optimistic: ActivityLogResponse = {
        id: 'pending-' + crypto.randomUUID(),
        workspaceId: input.workspaceId, entityType: input.kind, entityId: input.id,
        action: input.kind + '.commented', actorType: 'user', actorUserId: '',
        aiConnectionId: null, source: 'web', createdAt: new Date().toISOString(), summary: { body: input.body },
      }
      edit(input, (items) => [optimistic, ...items])
      return optimistic.id
    },
    onSuccess: (comment, input, pending) => edit(input, (items) => [comment, ...items.filter((event) => event.id !== pending && event.id !== comment.id)]),
    onError: (_, input, pending) => edit(input, (items) => items.filter((event) => event.id !== pending)),
    onSettled: (_, __, input) => {
      const pending = client.isMutating({
        mutationKey,
        predicate: (mutation) => (mutation.state.variables as Input | undefined)?.workspaceId === input.workspaceId,
      })
      if (pending <= 1) return refreshResources(client, input.workspaceId, ['activities'])
    },
  })
}
