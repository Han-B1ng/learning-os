import { apiClient } from './client'

export interface OwnerSession {
  authenticated: boolean
  authRequired: boolean
  user: { id: string; email: string; displayName: string } | null
}

export async function fetchOwnerSession(): Promise<OwnerSession> {
  const { data } = await apiClient.get<OwnerSession>('/api/v1/auth/session')
  if (typeof data?.authenticated !== 'boolean' || typeof data?.authRequired !== 'boolean') {
    throw new Error('会话接口返回了无效响应。')
  }
  return data
}

export async function unlockOwnerSession(passcode: string): Promise<void> {
  await apiClient.post('/api/v1/auth/unlock', { passcode })
}

export async function logoutOwnerSession(): Promise<void> {
  await apiClient.post('/api/v1/auth/logout')
}
