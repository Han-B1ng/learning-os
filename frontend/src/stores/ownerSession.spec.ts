import { QueryClient } from '@tanstack/vue-query'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getMcpEndpoint } from '@/api/aiConnections'
import { apiClient, runCoordinatedRefresh, watchUnauthorizedRequests } from '@/api/client'
import { hydrateBootstrapCache, queryKeys } from '@/api/queries'
import type { BootstrapResponse } from '@/api/types'
import {
  BOOTSTRAP_SNAPSHOT_STORAGE_KEY,
  clearBootstrapSnapshot,
  saveBootstrapSnapshot,
} from './bootstrapSnapshot'
import { useOwnerSessionStore } from './ownerSession'

const originalAdapter = apiClient.defaults.adapter
const bootstrapPath = '/api/v1/bootstrap'
const loginPath = '/api/v1/auth/login'
const refreshPath = '/api/v1/auth/refresh'
const logoutPath = '/api/v1/auth/logout'
const workspacePath = '/api/v1/workspaces'

function response(config: InternalAxiosRequestConfig, status: number, data: unknown = null) {
  return { config, status, statusText: String(status), data, headers: {} }
}

function failure(config: InternalAxiosRequestConfig, status: number) {
  return new AxiosError('Request failed', undefined, config, undefined, response(config, status))
}

function bootstrapReply(
  session: BootstrapResponse['session'],
  extra: Partial<Omit<BootstrapResponse, 'session'>> = {},
): BootstrapResponse {
  return {
    session,
    workspaces: extra.workspaces ?? [],
    activeWorkspaceId: extra.activeWorkspaceId ?? null,
    bootstrapData: extra.bootstrapData ?? null,
  }
}

beforeEach(() => {
  clearBootstrapSnapshot()
  setActivePinia(createPinia())
})
afterEach(() => {
  clearBootstrapSnapshot()
  apiClient.defaults.adapter = originalAdapter
  vi.unstubAllGlobals()
})

describe('owner workbench session', () => {
  it('requires a verified bootstrap session before unlocking via login and clears it on logout', async () => {
    const session = useOwnerSessionStore()
    const paths: (string | undefined)[] = []
    let cookieAccepted = false
    apiClient.defaults.adapter = async (config) => {
      paths.push(config.url)
      expect(config.withCredentials).toBe(true)
      if (config.url === refreshPath) {
        throw failure(config, 401)
      }
      if (config.url === loginPath) {
        expect(JSON.parse(config.data)).toEqual({ email: 'owner@learningos.local', password: 'test-password' })
        cookieAccepted = true
        return response(config, 200)
      }
      if (config.url === logoutPath) {
        cookieAccepted = false
        return response(config, 204)
      }
      return response(config, 200, bootstrapReply({ authenticated: cookieAccepted, authRequired: true, user: null }))
    }

    expect(session.phase).toBe('checking')
    await session.checkSession()
    expect(session.phase).toBe('locked')
    await session.login('owner@learningos.local', 'test-password')
    expect(session.phase).toBe('unlocked')
    expect(session.authRequired).toBe(true)
    await session.lock()
    expect(session.phase).toBe('locked')
    expect(paths).toEqual([bootstrapPath, refreshPath, loginPath, bootstrapPath, logoutPath])
  })

  it('silently refreshes on cold open when access token expired and hydrates 1-RTT bootstrap cache', async () => {
    const session = useOwnerSessionStore()
    const paths: (string | undefined)[] = []
    let refreshed = false
    const wsId = '01900000-0000-7000-8000-000000000055'
    const activeUser = {
      id: '01900000-0000-7000-8000-000000000010',
      email: 'cold@learningos.local',
      displayName: 'Cold Open User',
      systemRole: 'user' as const,
    }

    apiClient.defaults.adapter = async (config) => {
      paths.push(config.url)
      if (config.url === refreshPath) {
        refreshed = true
        return response(config, 200, { session: { authenticated: true, authRequired: true, user: activeUser } })
      }
      return response(
        config,
        200,
        bootstrapReply(
          {
            authenticated: refreshed,
            authRequired: true,
            currentSessionId: refreshed ? '01900000-0000-7000-8000-000000000099' : null,
            user: refreshed ? activeUser : null,
          },
          refreshed
            ? {
                workspaces: [
                  {
                    id: wsId,
                    name: 'My Study',
                    icon: null,
                    issuePrefix: 'STD',
                    version: 1,
                    createdAt: '2026-12-15T00:00:00Z',
                    updatedAt: '2026-12-15T00:00:00Z',
                  },
                ],
                activeWorkspaceId: wsId,
                bootstrapData: {
                  tree: [],
                  inbox: [],
                  views: [],
                  statuses: [
                    {
                      id: '01900000-0000-7000-8000-000000000077',
                      scopeNodeId: null,
                      name: 'Todo',
                      color: '#64748b',
                      category: 'todo',
                      sort: 1,
                      isDefault: true,
                    },
                  ],
                },
              }
            : {},
        ),
      )
    }

    await session.checkSession(wsId)
    expect(session.phase).toBe('unlocked')
    expect(session.user?.email).toBe('cold@learningos.local')
    expect(session.bootstrapPayload?.activeWorkspaceId).toBe(wsId)
    expect(paths).toEqual([bootstrapPath, refreshPath, bootstrapPath])

    const queryClient = new QueryClient()
    hydrateBootstrapCache(queryClient, session.bootstrapPayload!)
    expect(queryClient.getQueryData(queryKeys.workspaces)).toHaveLength(1)
    expect(queryClient.getQueryData(queryKeys.tree(wsId, false))).toEqual([])
    expect(queryClient.getQueryData(queryKeys.inbox(wsId, {}))).toEqual([])
    expect(queryClient.getQueryData(['workspaces', wsId, 'views', null])).toEqual([])
    expect(queryClient.getQueryData(queryKeys.statuses(wsId))).toHaveLength(1)
  })

  it('does not silently refresh right after explicit logout', async () => {
    const session = useOwnerSessionStore()
    let refreshCalls = 0
    let authenticated = true

    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) {
        refreshCalls += 1
        authenticated = true
        return response(config, 200)
      }
      if (config.url === logoutPath) {
        authenticated = false
        return response(config, 204)
      }
      return response(config, 200, bootstrapReply({ authenticated, authRequired: true, user: null }))
    }

    await session.checkSession()
    expect(session.phase).toBe('unlocked')
    await session.logout()
    expect(session.phase).toBe('locked')

    await session.checkSession()
    expect(session.phase).toBe('locked')
    expect(refreshCalls).toBe(0)
  })

  it('does not open the workbench when the browser does not retain the cookie', async () => {
    const session = useOwnerSessionStore()
    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) throw failure(config, 401)
      return response(config, 200, bootstrapReply({ authenticated: false, authRequired: true, user: null }))
    }

    await session.checkSession()
    await session.login('owner@learningos.local', 'test-password')
    expect(session.phase).toBe('locked')
    expect(session.unlockError).toContain('Cookie')
  })

  it('opens a verified development session with no lock action', async () => {
    const session = useOwnerSessionStore()
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) =>
      response(config, 200, bootstrapReply({ authenticated: true, authRequired: false, user: null })),
    )
    apiClient.defaults.adapter = adapter

    await session.checkSession()
    await session.lock()
    expect(session.phase).toBe('unlocked')
    expect(adapter).toHaveBeenCalledTimes(1)
  })

  it('keeps the gate closed for invalid session responses and rate-limited logins', async () => {
    const session = useOwnerSessionStore()
    apiClient.defaults.adapter = async (config) => response(config, 200, '<html>')
    await session.checkSession()
    expect(session.phase).toBe('unavailable')

    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) throw failure(config, 401)
      if (config.url === loginPath) throw failure(config, 429)
      return response(config, 200, bootstrapReply({ authenticated: false, authRequired: true, user: null }))
    }
    await session.checkSession()
    await session.login('owner@learningos.local', 'test-password')
    expect(session.phase).toBe('locked')
    expect(session.unlockError).toContain('冷却')
  })

  it('does not treat a rejected login as a session expiry', async () => {
    const unauthorized = vi.fn()
    const stop = watchUnauthorizedRequests(unauthorized)
    apiClient.defaults.adapter = async (config) => { throw failure(config, 401) }

    try {
      await expect(apiClient.post(loginPath)).rejects.toMatchObject({ response: { status: 401 } })
      expect(unauthorized).not.toHaveBeenCalled()
      await expect(apiClient.get(workspacePath)).rejects.toMatchObject({ response: { status: 401 } })
      expect(unauthorized).toHaveBeenCalledOnce()
    } finally {
      stop()
    }
  })

  it('ignores an old request that returns after its session was locked', async () => {
    const oldSession = vi.fn()
    let releaseResponse = () => {}
    apiClient.defaults.adapter = (config) => new Promise((_resolve, reject) => {
      releaseResponse = () => reject(failure(config, 401))
    })
    const stopOldSession = watchUnauthorizedRequests(oldSession)
    const responsePromise = apiClient.get(workspacePath)
    stopOldSession()

    const newSession = vi.fn()
    const stopNewSession = watchUnauthorizedRequests(newSession)
    try {
      releaseResponse()
      await expect(responsePromise).rejects.toMatchObject({ response: { status: 401 } })
      expect(oldSession).not.toHaveBeenCalled()
      expect(newSession).not.toHaveBeenCalled()
    } finally {
      stopNewSession()
    }
  })

  it('advertises MCP on the same HTTPS origin', () => {
    expect(getMcpEndpoint('https://learning.example.test')).toBe('https://learning.example.test/mcp')
  })

  it('supports email/password login, invite registration, and admin role detection', async () => {
    const session = useOwnerSessionStore()
    let activeUser: { id: string; email: string; displayName: string; systemRole: 'admin' | 'user' } | null = null

    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) {
        throw failure(config, 401)
      }
      if (config.url === loginPath) {
        const body = JSON.parse(config.data)
        expect(body).toEqual({ email: 'admin@learningos.local', password: 'secret-password' })
        activeUser = {
          id: '01900000-0000-7000-8000-000000000001',
          email: 'admin@learningos.local',
          displayName: 'Admin',
          systemRole: 'admin',
        }
        return response(config, 200, { session: { authenticated: true, authRequired: true, user: activeUser } })
      }
      if (config.url === '/api/v1/auth/register') {
        const body = JSON.parse(config.data)
        expect(body.inviteCode).toBe('LOS-ABCD-EFGH-IJKL')
        activeUser = {
          id: '01900000-0000-7000-8000-000000000002',
          email: body.email,
          displayName: body.displayName,
          systemRole: 'user',
        }
        return response(config, 201, { session: { authenticated: true, authRequired: true, user: activeUser } })
      }
      if (config.url === logoutPath) {
        activeUser = null
        return response(config, 204)
      }
      return response(
        config,
        200,
        bootstrapReply({
          authenticated: activeUser !== null,
          authRequired: true,
          registrationMode: 'invite_only',
          user: activeUser,
        }),
      )
    }

    await session.checkSession()
    expect(session.phase).toBe('locked')

    await session.login('admin@learningos.local', 'secret-password')
    expect(session.phase).toBe('unlocked')
    expect(session.isAdmin).toBe(true)

    await session.logout()
    expect(session.phase).toBe('locked')
    expect(session.user).toBeNull()

    await session.register('new@learningos.local', 'New Learner', 'StrongPass123!', 'los-abcd-efgh-ijkl')
    expect(session.phase).toBe('unlocked')
    expect(session.isAdmin).toBe(false)
    expect(session.user?.email).toBe('new@learningos.local')
  })

  it('deduplicates concurrent 401 responses with single-flight refresh and replays requests', async () => {
    const unauthorized = vi.fn()
    const stop = watchUnauthorizedRequests(unauthorized)
    let refreshed = false
    let refreshCalls = 0

    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) {
        refreshCalls += 1
        await new Promise((r) => setTimeout(r, 15))
        refreshed = true
        return response(config, 200, { session: { authenticated: true, authRequired: true, user: null } })
      }
      if (!refreshed) {
        throw failure(config, 401)
      }
      return response(config, 200, [{ id: 'ws-1' }])
    }

    try {
      const [r1, r2, r3] = await Promise.all([
        apiClient.get(workspacePath),
        apiClient.get(workspacePath),
        apiClient.get(workspacePath),
      ])
      expect(refreshCalls).toBe(1)
      expect(r1.data).toEqual([{ id: 'ws-1' }])
      expect(r2.data).toEqual([{ id: 'ws-1' }])
      expect(r3.data).toEqual([{ id: 'ws-1' }])
      expect(unauthorized).not.toHaveBeenCalled()
    } finally {
      stop()
    }
  })

  it('coordinates refresh via Web Locks API when available', async () => {
    const lockRequest = vi.fn(async (_name: string, callback: () => Promise<boolean>) => callback())
    vi.stubGlobal('navigator', {
      ...globalThis.navigator,
      locks: { request: lockRequest },
    })

    let refreshCalls = 0
    apiClient.defaults.adapter = async (config) => {
      if (config.url === refreshPath) {
        refreshCalls += 1
        return response(config, 200, { session: { authenticated: true, authRequired: true, user: null } })
      }
      return response(config, 200, { authenticated: true, authRequired: true, user: null })
    }

    const ok = await runCoordinatedRefresh()
    expect(ok).toBe(true)
    expect(lockRequest).toHaveBeenCalledWith('learning-os-auth-refresh', expect.any(Function))
    expect(refreshCalls).toBe(1)
  })

  it('optimistically hydrates 0ms session from localStorage snapshot and clears it immediately on logout or 401 expiry', async () => {
    const wsId = '01900000-0000-7000-8000-000000000055'
    const cachedUser = {
      id: '01900000-0000-7000-8000-000000000010',
      email: 'cached@learningos.local',
      displayName: 'Cached User',
      systemRole: 'user' as const,
    }
    const snapshot = bootstrapReply(
      {
        authenticated: true,
        authRequired: true,
        currentSessionId: '01900000-0000-7000-8000-000000000099',
        user: cachedUser,
      },
      {
        workspaces: [
          {
            id: wsId,
            name: 'Study Space',
            icon: null,
            issuePrefix: 'STD',
            version: 1,
            createdAt: '2026-12-15T00:00:00Z',
            updatedAt: '2026-12-15T00:00:00Z',
          },
        ],
        activeWorkspaceId: wsId,
        bootstrapData: {
          tree: [],
          inbox: [],
          views: [],
          statuses: [],
          tasks: [],
          cycles: [],
        },
      },
    )

    const storageMap = new Map<string, string>()
    vi.stubGlobal('window', {
      localStorage: {
        getItem: (k: string) => storageMap.get(k) ?? null,
        setItem: (k: string, v: string) => {
          storageMap.set(k, v)
        },
        removeItem: (k: string) => {
          storageMap.delete(k)
        },
      },
    })

    saveBootstrapSnapshot(snapshot)
    expect(storageMap.has(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)).toBe(true)

    setActivePinia(createPinia())
    const session = useOwnerSessionStore()
    expect(session.phase).toBe('unlocked')
    expect(session.user?.email).toBe('cached@learningos.local')
    expect(session.optimisticHydrated).toBe(true)

    const queryClient = new QueryClient()
    hydrateBootstrapCache(queryClient, session.bootstrapPayload!)
    expect(queryClient.getQueryData(queryKeys.tasks(wsId, { includeInbox: false }))).toEqual([])
    expect(queryClient.getQueryData(['workspaces', wsId, 'planning', 'cycles'])).toEqual([])

    // 401 expiry clears snapshot at 0ms
    session.expireSession()
    expect(session.phase).toBe('locked')
    expect(session.user).toBeNull()
    expect(storageMap.has(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)).toBe(false)

    // Re-save and verify logout clears snapshot at 0ms
    saveBootstrapSnapshot(snapshot)
    setActivePinia(createPinia())
    const session2 = useOwnerSessionStore()
    apiClient.defaults.adapter = async (config) => response(config, 204)
    await session2.logout()
    expect(session2.phase).toBe('locked')
    expect(storageMap.has(BOOTSTRAP_SNAPSHOT_STORAGE_KEY)).toBe(false)
  })
})
