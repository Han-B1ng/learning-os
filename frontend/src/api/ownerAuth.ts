import { apiClient } from './client'
import type {
  ActiveSessionView,
  AdminUserView,
  AuthTokenResponse,
  BootstrapResponse,
  ChangePasswordRequest,
  ChangePasswordResponse,
  CreateInviteRequest,
  CurrentUser,
  InviteView,
  LoginRequest,
  RegisterRequest,
  RevokeOthersResponse,
  SessionState,
  UpdateProfileRequest,
  UpdateUserStatusRequest,
} from './types'

export type {
  ActiveSessionView,
  AdminUserView,
  AuthTokenResponse,
  BootstrapResponse,
  ChangePasswordRequest,
  ChangePasswordResponse,
  CreateInviteRequest,
  CurrentUser,
  InviteView,
  LoginRequest,
  RegisterRequest,
  RevokeOthersResponse,
  SessionState,
  UpdateProfileRequest,
  UpdateUserStatusRequest,
}
export type OwnerSession = SessionState

export async function fetchOwnerSession(): Promise<OwnerSession> {
  const { data } = await apiClient.get<OwnerSession>('/api/v1/auth/session')
  if (typeof data?.authenticated !== 'boolean' || typeof data?.authRequired !== 'boolean') {
    throw new Error('会话接口返回了无效响应。')
  }
  return data
}

export async function fetchBootstrap(workspaceId?: string | null): Promise<BootstrapResponse> {
  const params = workspaceId ? { workspaceId } : undefined
  const { data } = await apiClient.get<BootstrapResponse>('/api/v1/bootstrap', { params })
  if (
    !data ||
    typeof data !== 'object' ||
    typeof data.session?.authenticated !== 'boolean' ||
    typeof data.session?.authRequired !== 'boolean'
  ) {
    throw new Error('初始化接口返回了无效响应。')
  }
  return data
}

export async function loginWithPassword(payload: LoginRequest): Promise<AuthTokenResponse> {
  const { data } = await apiClient.post<AuthTokenResponse>('/api/v1/auth/login', payload)
  return data
}

export async function registerWithInvite(payload: RegisterRequest): Promise<AuthTokenResponse> {
  const { data } = await apiClient.post<AuthTokenResponse>('/api/v1/auth/register', payload)
  return data
}

export async function refreshAuthSession(): Promise<AuthTokenResponse> {
  const { data } = await apiClient.post<AuthTokenResponse>('/api/v1/auth/refresh')
  return data
}

export async function logoutOwnerSession(): Promise<void> {
  await apiClient.post('/api/v1/auth/logout')
}

export async function updateAuthProfile(payload: UpdateProfileRequest): Promise<CurrentUser> {
  const { data } = await apiClient.patch<CurrentUser>('/api/v1/auth/profile', payload)
  return data
}

export async function changeAuthPassword(payload: ChangePasswordRequest): Promise<ChangePasswordResponse> {
  const { data } = await apiClient.post<ChangePasswordResponse>('/api/v1/auth/change-password', payload)
  return data
}

export async function listActiveSessions(): Promise<ActiveSessionView[]> {
  const { data } = await apiClient.get<ActiveSessionView[]>('/api/v1/auth/sessions')
  return data
}

export async function revokeActiveSession(sessionId: string): Promise<void> {
  await apiClient.delete(`/api/v1/auth/sessions/${sessionId}`)
}

export async function revokeOtherSessions(): Promise<RevokeOthersResponse> {
  const { data } = await apiClient.post<RevokeOthersResponse>('/api/v1/auth/sessions/revoke-others')
  return data
}

export async function listAdminInvites(): Promise<InviteView[]> {
  const { data } = await apiClient.get<InviteView[]>('/api/v1/admin/invites')
  return data
}

export async function createAdminInvite(payload: CreateInviteRequest): Promise<InviteView> {
  const { data } = await apiClient.post<InviteView>('/api/v1/admin/invites', payload)
  return data
}

export async function revokeAdminInvite(inviteId: string): Promise<void> {
  await apiClient.delete(`/api/v1/admin/invites/${inviteId}`)
}

export async function listAdminUsers(): Promise<AdminUserView[]> {
  const { data } = await apiClient.get<AdminUserView[]>('/api/v1/admin/users')
  return data
}

export async function updateAdminUserStatus(
  userId: string,
  payload: UpdateUserStatusRequest,
): Promise<AdminUserView> {
  const { data } = await apiClient.patch<AdminUserView>(`/api/v1/admin/users/${userId}`, payload)
  return data
}
