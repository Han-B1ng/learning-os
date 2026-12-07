import { apiClient } from './client'
import type { CurrentUser, SessionState, UnlockRequest } from './types'

export type { CurrentUser, SessionState, UnlockRequest }
export type OwnerSession = SessionState

export async function fetchOwnerSession(): Promise<OwnerSession> {
  const { data } = await apiClient.get<OwnerSession>('/api/v1/auth/session')
  if (typeof data?.authenticated !== 'boolean' || typeof data?.authRequired !== 'boolean') {
    throw new Error('会话接口返回了无效响应。')
  }
  return data
}

export async function unlockOwnerSession(passcode: string): Promise<void> {
  const payload: UnlockRequest = { passcode }
  await apiClient.post('/api/v1/auth/unlock', payload)
}

export async function logoutOwnerSession(): Promise<void> {
  await apiClient.post('/api/v1/auth/logout')
}
