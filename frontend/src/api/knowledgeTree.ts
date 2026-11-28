import { apiClient } from './client'
import type {
  CreateKnowledgeNodeRequest,
  KnowledgeNodeResponse,
  KnowledgeTreeNodeResponse,
  MoveKnowledgeNodeRequest,
  UpdateKnowledgeNodeRequest,
  UUID,
} from './types'

export async function getKnowledgeTree(
  workspaceId: UUID,
): Promise<KnowledgeTreeNodeResponse[]> {
  const { data } = await apiClient.get<KnowledgeTreeNodeResponse[]>(
    `/api/v1/workspaces/${workspaceId}/tree`,
  )
  return data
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
