import { apiClient } from './client'

export interface HealthResponse {
  status: string
  service: string
  database: string
  timestamp: string
}

export async function fetchHealth(): Promise<HealthResponse> {
  const { data } = await apiClient.get<HealthResponse>('/api/v1/health')
  return data
}
