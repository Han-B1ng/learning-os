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
})
