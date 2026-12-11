import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getMcpEndpoint } from '@/api/aiConnections'
import { apiClient, watchUnauthorizedRequests } from '@/api/client'
import { useOwnerSessionStore } from './ownerSession'

const originalAdapter = apiClient.defaults.adapter
const sessionPath = '/api/v1/auth/session'
const unlockPath = '/api/v1/auth/unlock'
const logoutPath = '/api/v1/auth/logout'
const workspacePath = '/api/v1/workspaces'

function response(config: InternalAxiosRequestConfig, status: number, data: unknown = null) {
  return { config, status, statusText: String(status), data, headers: {} }
}

function failure(config: InternalAxiosRequestConfig, status: number) {
  return new AxiosError('Request failed', undefined, config, undefined, response(config, status))
}

beforeEach(() => setActivePinia(createPinia()))
afterEach(() => { apiClient.defaults.adapter = originalAdapter })

describe('owner workbench session', () => {
  it('requires a verified session before unlocking and clears it on logout', async () => {
    const session = useOwnerSessionStore()
    const paths: (string | undefined)[] = []
    let cookieAccepted = false
    apiClient.defaults.adapter = async (config) => {
      paths.push(config.url)
      expect(config.withCredentials).toBe(true)
      if (config.url === unlockPath) {
        expect(JSON.parse(config.data)).toEqual({ passcode: 'test-input' })
        cookieAccepted = true
        return response(config, 200)
      }
      if (config.url === logoutPath) {
        cookieAccepted = false
        return response(config, 204)
      }
      return response(config, 200, { authenticated: cookieAccepted, authRequired: true, user: null })
    }

    expect(session.phase).toBe('checking')
    await session.checkSession()
    expect(session.phase).toBe('locked')
    await session.unlock('test-input')
    expect(session.phase).toBe('unlocked')
    expect(session.authRequired).toBe(true)
    await session.lock()
    expect(session.phase).toBe('locked')
    expect(paths).toEqual([sessionPath, unlockPath, sessionPath, logoutPath])
  })

  it('does not open the workbench when the browser does not retain the cookie', async () => {
    const session = useOwnerSessionStore()
    apiClient.defaults.adapter = async (config) =>
      response(config, 200, { authenticated: false, authRequired: true, user: null })

    await session.checkSession()
    await session.unlock('test-input')
    expect(session.phase).toBe('locked')
    expect(session.unlockError).toContain('Cookie')
  })

  it('opens a verified development session with no lock action', async () => {
    const session = useOwnerSessionStore()
    const adapter = vi.fn(async (config: InternalAxiosRequestConfig) =>
      response(config, 200, { authenticated: true, authRequired: false, user: null }))
    apiClient.defaults.adapter = adapter

    await session.checkSession()
    await session.lock()
    expect(session.phase).toBe('unlocked')
    expect(adapter).toHaveBeenCalledTimes(1)
  })

  it('keeps the gate closed for invalid session responses and rate-limited unlocks', async () => {
    const session = useOwnerSessionStore()
    apiClient.defaults.adapter = async (config) => response(config, 200, '<html>')
    await session.checkSession()
    expect(session.phase).toBe('unavailable')

    apiClient.defaults.adapter = async (config) => {
      if (config.url === unlockPath) throw failure(config, 429)
      return response(config, 200, { authenticated: false, authRequired: true, user: null })
    }
    await session.checkSession()
    await session.unlock('test-input')
    expect(session.phase).toBe('locked')
    expect(session.unlockError).toContain('尝试次数过多')
  })

  it('does not treat a rejected unlock as a session expiry', async () => {
    const unauthorized = vi.fn()
    const stop = watchUnauthorizedRequests(unauthorized)
    apiClient.defaults.adapter = async (config) => { throw failure(config, 401) }

    try {
      await expect(apiClient.post(unlockPath)).rejects.toMatchObject({ response: { status: 401 } })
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
      if (config.url === '/api/v1/auth/login') {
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
      return response(config, 200, {
        authenticated: activeUser !== null,
        authRequired: true,
        registrationMode: 'invite_only',
        user: activeUser,
      })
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
      if (config.url === '/api/v1/auth/refresh') {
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
})
