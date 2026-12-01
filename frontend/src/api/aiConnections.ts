import { apiClient } from './client'
import type {
  AiConnectionResponse,
  CreateAiConnectionRequest,
  CreateAiConnectionResponse,
  UUID,
} from './types'

export async function listConnections(): Promise<AiConnectionResponse[]> {
  const { data } = await apiClient.get<AiConnectionResponse[]>('/api/v1/ai-connections')
  return data
}

export async function createConnection(
  payload: CreateAiConnectionRequest,
): Promise<CreateAiConnectionResponse> {
  const { data } = await apiClient.post<CreateAiConnectionResponse>('/api/v1/ai-connections', payload)
  return data
}

export async function revokeConnection(connectionId: UUID): Promise<AiConnectionResponse> {
  const { data } = await apiClient.post<AiConnectionResponse>(
    `/api/v1/ai-connections/${connectionId}/revoke`,
  )
  return data
}

export function getMcpEndpoint(origin = window.location.origin): string {
  return new URL('/mcp', origin).href
}
