import axios, { type InternalAxiosRequestConfig } from 'axios'

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '',
  timeout: 10000,
  withCredentials: true,
  headers: {
    Accept: 'application/json',
  },
})

const AUTH_NO_REFRESH_PATHS = new Set([
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/session',
  '/api/v1/auth/logout',
  '/api/v1/bootstrap',
  '/api/v1/openapi.json',
  '/api/v1/mcp/skill.md',
])

const AUTH_REFRESH_LOCK_NAME = 'learning-os-auth-refresh'
const AUTH_BROADCAST_CHANNEL = 'learning-os-auth'

type AuthBroadcastMessage =
  | { type: 'refreshed'; at: number }
  | { type: 'logout'; at: number }

type RetryableRequestConfig = InternalAxiosRequestConfig & {
  _retriedAfterRefresh?: boolean
}

let refreshInFlight: Promise<boolean> | null = null
let lastCrossTabRefreshAt = 0
let sharedBroadcastChannel: BroadcastChannel | null = null
const logoutListeners = new Set<() => void>()

function ensureBroadcastChannel(): BroadcastChannel | null {
  if (typeof BroadcastChannel === 'undefined') {
    return null
  }
  if (!sharedBroadcastChannel) {
    try {
      sharedBroadcastChannel = new BroadcastChannel(AUTH_BROADCAST_CHANNEL)
      sharedBroadcastChannel.onmessage = (event: MessageEvent<AuthBroadcastMessage>) => {
        const msg = event.data
        if (!msg || typeof msg !== 'object') return
        if (msg.type === 'refreshed' && typeof msg.at === 'number') {
          lastCrossTabRefreshAt = Math.max(lastCrossTabRefreshAt, msg.at)
        } else if (msg.type === 'logout') {
          for (const listener of logoutListeners) {
            listener()
          }
        }
      }
    } catch {
      sharedBroadcastChannel = null
    }
  }
  return sharedBroadcastChannel
}

function postAuthBroadcast(message: AuthBroadcastMessage) {
  const channel = ensureBroadcastChannel()
  try {
    channel?.postMessage(message)
  } catch {
    // Ignore BroadcastChannel posting errors in restricted environments.
  }
}

export function broadcastAuthLogout() {
  postAuthBroadcast({ type: 'logout', at: Date.now() })
}

export function subscribeAuthBroadcast(handlers: { onLogout?: () => void }): () => void {
  ensureBroadcastChannel()
  const onLogout = handlers.onLogout
  if (onLogout) {
    logoutListeners.add(onLogout)
  }
  return () => {
    if (onLogout) {
      logoutListeners.delete(onLogout)
    }
  }
}

async function performRefreshCall(): Promise<boolean> {
  try {
    await apiClient.post('/api/v1/auth/refresh')
    const now = Date.now()
    lastCrossTabRefreshAt = Math.max(lastCrossTabRefreshAt, now)
    postAuthBroadcast({ type: 'refreshed', at: now })
    return true
  } catch {
    return false
  }
}

async function checkSessionAuthenticated(): Promise<boolean> {
  try {
    const { data } = await apiClient.get<{ authenticated?: boolean }>('/api/v1/auth/session')
    return data?.authenticated === true
  } catch {
    return false
  }
}

/**
 * Coordinates refresh-token rotation across both concurrent in-tab requests and multiple
 * browser tabs via Web Locks API + BroadcastChannel, falling back cleanly to an in-process
 * single-flight Promise when Web Locks are unavailable.
 */
export async function runCoordinatedRefresh(): Promise<boolean> {
  if (refreshInFlight) {
    return refreshInFlight
  }

  ensureBroadcastChannel()
  const baselineRefreshAt = lastCrossTabRefreshAt

  const execute = async (): Promise<boolean> => {
    const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined
    if (locks && typeof locks.request === 'function') {
      return locks.request(AUTH_REFRESH_LOCK_NAME, async () => {
        // If a sibling tab completed a refresh while we waited for the lock, verify
        // the updated cookie via /session instead of re-submitting a rotated refresh token.
        if (lastCrossTabRefreshAt > baselineRefreshAt) {
          if (await checkSessionAuthenticated()) {
            return true
          }
        }
        return performRefreshCall()
      })
    }
    return performRefreshCall()
  }

  refreshInFlight = execute().finally(() => {
    refreshInFlight = null
  })
  return refreshInFlight
}

export function watchUnauthorizedRequests(onUnauthorized: () => void): () => void {
  // Axios snapshots its interceptors when a request starts. Ignore responses from
  // requests still in flight after their originating session has been locked.
  let active = true
  const interceptor = apiClient.interceptors.response.use(undefined, async (error: unknown) => {
    if (!active || !axios.isAxiosError(error) || error.response?.status !== 401) {
      return Promise.reject(error)
    }

    const config = error.config as RetryableRequestConfig | undefined
    const url = config?.url ?? ''
    if (AUTH_NO_REFRESH_PATHS.has(url)) {
      return Promise.reject(error)
    }

    if (config && !config._retriedAfterRefresh) {
      const refreshed = await runCoordinatedRefresh()
      if (!active) {
        return Promise.reject(error)
      }
      if (refreshed) {
        config._retriedAfterRefresh = true
        return apiClient.request(config)
      }
    }

    if (active) {
      onUnauthorized()
    }
    return Promise.reject(error)
  })
  return () => {
    active = false
    apiClient.interceptors.response.eject(interceptor)
  }
}

export interface NormalizedApiError {
  status: number | null
  message: string
  detail?: string
  retryAfterSeconds?: number
  isConflict: boolean
  isCycleError: boolean
  isNetworkError: boolean
}

export function normalizeApiError(error: unknown): NormalizedApiError {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? null
    const data = error.response?.data as Record<string, unknown> | undefined
    const retryHeader = error.response?.headers?.['retry-after']
    const parsedRetry = typeof retryHeader === 'string' ? Number.parseInt(retryHeader, 10) : Number.NaN
    const retryAfterSeconds = Number.isFinite(parsedRetry) && parsedRetry > 0 ? parsedRetry : undefined

    const rawDetail =
      (typeof data?.detail === 'string' && data.detail) ||
      (typeof data?.message === 'string' && data.message) ||
      (typeof data?.title === 'string' && data.title) ||
      error.message ||
      '请求失败，请稍后重试'

    const lower = rawDetail.toLowerCase()
    const isCycleError =
      status === 409 &&
      (lower.includes('cycle') ||
        lower.includes('descendant') ||
        lower.includes('self') ||
        lower.includes('环'))

    let friendlyMessage = rawDetail
    if (isCycleError) {
      friendlyMessage = '无法移动节点：不能将节点移动到自身或其子节点下（环路冲突 409）。'
    } else if (status === 409) {
      friendlyMessage = `数据版本冲突（409）：${rawDetail}。已建议刷新最新数据后重试。`
    } else if (!error.response) {
      friendlyMessage = '暂时无法连接到服务，请稍后重试。'
    }

    return {
      status,
      message: friendlyMessage,
      detail: rawDetail,
      retryAfterSeconds,
      isConflict: status === 409,
      isCycleError,
      isNetworkError: !error.response,
    }
  }

  return {
    status: null,
    message: error instanceof Error ? error.message : '未知错误',
    isConflict: false,
    isCycleError: false,
    isNetworkError: false,
  }
}
