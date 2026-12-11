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
  '/api/v1/auth/unlock',
  '/api/v1/auth/session',
  '/api/v1/auth/logout',
])

type RetryableRequestConfig = InternalAxiosRequestConfig & {
  _retriedAfterRefresh?: boolean
}

let refreshInFlight: Promise<boolean> | null = null

async function runSingleFlightRefresh(): Promise<boolean> {
  if (refreshInFlight) {
    return refreshInFlight
  }
  refreshInFlight = apiClient
    .post('/api/v1/auth/refresh')
    .then(() => true)
    .catch(() => false)
    .finally(() => {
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
      const refreshed = await runSingleFlightRefresh()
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
