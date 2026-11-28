import axios from 'axios'

export const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '',
  timeout: 10000,
  headers: {
    Accept: 'application/json',
  },
})

export interface NormalizedApiError {
  status: number | null
  message: string
  detail?: string
  isConflict: boolean
  isCycleError: boolean
  isNetworkError: boolean
}

export function normalizeApiError(error: unknown): NormalizedApiError {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? null
    const data = error.response?.data as Record<string, unknown> | undefined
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
      friendlyMessage = '无法连接到后端服务，请确认后端已启动（默认 http://localhost:8080）。'
    }

    return {
      status,
      message: friendlyMessage,
      detail: rawDetail,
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
