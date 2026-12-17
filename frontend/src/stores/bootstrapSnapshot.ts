import type { BootstrapResponse } from '@/api/types'

export const BOOTSTRAP_SNAPSHOT_STORAGE_KEY = 'learning-os:bootstrap-snapshot:v1'
const SNAPSHOT_MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000
const MAX_SNAPSHOT_BYTES = 450_000

interface StoredBootstrapSnapshot {
  version: 1
  savedAt: number
  payload: BootstrapResponse
}

function getStorage(): Storage | null {
  try {
    if (typeof window === 'undefined' || !window.localStorage) return null
    return window.localStorage
  } catch {
    return null
  }
}

function compactPayload(payload: BootstrapResponse): BootstrapResponse {
  const data = payload.bootstrapData
  if (!data) return payload
  return {
    ...payload,
    bootstrapData: {
      tree: data.tree ?? [],
      inbox: (data.inbox ?? []).slice(0, 80),
      views: data.views ?? [],
      statuses: data.statuses ?? [],
      tasks: (data.tasks ?? []).slice(0, 150),
      cycles: (data.cycles ?? []).slice(0, 30),
    },
  }
}

export function readBootstrapSnapshot(): BootstrapResponse | null {
  const storage = getStorage()
  if (!storage) return null
  try {
    const raw = storage.getItem(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as Partial<StoredBootstrapSnapshot> | null
    if (
      !parsed ||
      parsed.version !== 1 ||
      typeof parsed.savedAt !== 'number' ||
      Date.now() - parsed.savedAt > SNAPSHOT_MAX_AGE_MS ||
      !parsed.payload ||
      parsed.payload.session?.authenticated !== true ||
      !Array.isArray(parsed.payload.workspaces)
    ) {
      storage.removeItem(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)
      return null
    }
    return parsed.payload
  } catch {
    clearBootstrapSnapshot()
    return null
  }
}

export function saveBootstrapSnapshot(payload: BootstrapResponse | null): void {
  const storage = getStorage()
  if (!storage) return
  if (!payload || payload.session?.authenticated !== true) {
    clearBootstrapSnapshot()
    return
  }
  try {
    const entry: StoredBootstrapSnapshot = {
      version: 1,
      savedAt: Date.now(),
      payload: compactPayload(payload),
    }
    let serialized = JSON.stringify(entry)
    if (serialized.length > MAX_SNAPSHOT_BYTES && entry.payload.bootstrapData) {
      entry.payload = {
        ...entry.payload,
        bootstrapData: {
          ...entry.payload.bootstrapData,
          tasks: [],
          cycles: [],
        },
      }
      serialized = JSON.stringify(entry)
    }
    if (serialized.length <= MAX_SNAPSHOT_BYTES) {
      storage.setItem(BOOTSTRAP_SNAPSHOT_STORAGE_KEY, serialized)
    }
  } catch {
    // Ignore QuotaExceededError or private browsing storage restrictions.
  }
}

export function clearBootstrapSnapshot(): void {
  const storage = getStorage()
  if (!storage) return
  try {
    storage.removeItem(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)
  } catch {
    // Ignore storage access errors.
  }
}
