import { apiClient } from './client'
import type {
  CreateKnowledgeNodeRequest,
  KnowledgeLinkResponse,
  KnowledgeNodeResponse,
  KnowledgeTreeNodeResponse,
  LocalGraphResponse,
  MoveKnowledgeNodeRequest,
  NodeBacklinksResponse,
  NodeVersionRequest,
  RestoreKnowledgeNodeRequest,
  UUID,
  UpdateKnowledgeNodeRequest,
} from './types'

export interface LocalGraphParams {
  depth?: 1 | 2
}

export async function createKnowledgeNode(
  workspaceId: UUID,
  payload: CreateKnowledgeNodeRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes`,
    payload,
  )
  return data
}

export async function permanentlyDeleteNode(workspaceId: UUID, nodeId: UUID): Promise<void> {
  await apiClient.delete(`/api/v1/workspaces/${workspaceId}/nodes/${nodeId}`)
}

export async function updateKnowledgeNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: UpdateKnowledgeNodeRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.patch<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}`,
    payload,
  )
  return data
}

export async function getBacklinks(workspaceId: UUID, nodeId: UUID): Promise<NodeBacklinksResponse> {
  const { data } = await apiClient.get<NodeBacklinksResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/backlinks`,
  )
  return data
}

export async function listNodeLinks(workspaceId: UUID, nodeId: UUID): Promise<KnowledgeLinkResponse[]> {
  const { data } = await apiClient.get<KnowledgeLinkResponse[]>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/links`,
  )
  return data
}

export async function getLocalGraph(
  workspaceId: UUID,
  nodeId: UUID,
  params?: LocalGraphParams,
): Promise<LocalGraphResponse> {
  const { data } = await apiClient.get<LocalGraphResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/local-graph`,
    { params },
  )
  return data
}

export async function moveKnowledgeNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: MoveKnowledgeNodeRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/move`,
    payload,
  )
  return data
}

export async function restoreNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: RestoreKnowledgeNodeRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/restore`,
    payload,
  )
  return data
}

export async function archiveNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: NodeVersionRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/archive`,
    payload,
  )
  return data
}

export async function unarchiveNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: NodeVersionRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/unarchive`,
    payload,
  )
  return data
}

export async function trashNode(
  workspaceId: UUID,
  nodeId: UUID,
  payload: NodeVersionRequest,
): Promise<KnowledgeNodeResponse> {
  const { data } = await apiClient.post<KnowledgeNodeResponse>(
    `/api/v1/workspaces/${workspaceId}/nodes/${nodeId}/trash`,
    payload,
  )
  return data
}

export async function getKnowledgeTree(
  workspaceId: UUID,
  options?: { includeArchived?: boolean },
): Promise<KnowledgeTreeNodeResponse[]> {
  const { data } = await apiClient.get<KnowledgeTreeNodeResponse[]>(
    `/api/v1/workspaces/${workspaceId}/tree`,
    { params: options?.includeArchived ? { includeArchived: true } : undefined },
  )
  return data
}
