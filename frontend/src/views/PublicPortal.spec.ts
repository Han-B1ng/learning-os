// @vitest-environment jsdom
import { createPinia, setActivePinia } from 'pinia'
import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { apiClient } from '@/api/client'
import { resolveSafeRedirect } from '@/router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import AuthView from './AuthView.vue'
import DocsView from './DocsView.vue'
import WelcomeView from './WelcomeView.vue'

const originalAdapter = apiClient.defaults.adapter

function createTestRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'home', component: { template: '<div>Home</div>' } },
      { path: '/welcome', name: 'welcome', component: WelcomeView, meta: { public: true } },
      { path: '/login', name: 'login', component: AuthView, meta: { public: true, authMode: 'login' } },
      { path: '/register', name: 'register', component: AuthView, meta: { public: true, authMode: 'register' } },
      { path: '/docs/:section?', name: 'docs', component: DocsView, meta: { public: true } },
    ],
  })
}

async function mountAt(path: string, setupSession?: (store: ReturnType<typeof useOwnerSessionStore>) => void) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const session = useOwnerSessionStore()
  session.phase = 'locked'
  setupSession?.(session)

  const router = createTestRouter()
  await router.push(path)
  await router.isReady()

  const host = document.createElement('div')
  document.body.appendChild(host)
  const app = createApp({ template: '<RouterView />' })
  app.use(pinia)
  app.use(router)
  app.mount(host)
  await nextTick()

  return {
    host,
    router,
    cleanup: () => {
      app.unmount()
      host.remove()
    },
  }
}

beforeEach(() => {
  document.body.innerHTML = ''
})

afterEach(() => {
  apiClient.defaults.adapter = originalAdapter
})

describe('Public Landing Page, Invite Auth, and /docs Developer Portal', () => {
  it('renders WelcomeView with interactive preview stages and docs/auth links', async () => {
    const { host, cleanup } = await mountAt('/welcome')
    try {
      expect(host.textContent).toContain('Learning OS')
      expect(host.textContent).toContain('凭邀请码注册')
      expect(host.textContent).toContain('开发者文档')

      const mcpTab = Array.from(host.querySelectorAll('button[role="tab"]')).find((btn) =>
        btn.textContent?.includes('MCP 实时同步'),
      ) as HTMLButtonElement | undefined
      expect(mcpTab).toBeTruthy()
      mcpTab?.click()
      await nextTick()
      expect(host.textContent).toContain('AI Agent 原生协作')
    } finally {
      cleanup()
    }
  })

  it('prefills invite code and switches to register mode from ?invite= query parameter', async () => {
    const { host, cleanup } = await mountAt('/login?invite=los-aaaa-bbbb-cccc')
    try {
      const inviteInput = host.querySelector('#auth-invite-code') as HTMLInputElement | null
      expect(inviteInput).not.toBeNull()
      expect(inviteInput?.value).toBe('LOS-AAAA-BBBB-CCCC')
      expect(host.textContent).toContain('注册并进入工作台')
    } finally {
      cleanup()
    }
  })

  it('renders /docs/auth and /docs/api interactive OpenAPI explorer with search', async () => {
    apiClient.defaults.adapter = async (config) => ({
      config,
      status: 200,
      statusText: '200',
      headers: {},
      data: {
        openapi: '3.0.1',
        info: { title: 'Learning OS API', version: '3.1.0' },
        paths: {
          '/api/v1/auth/login': {
            post: {
              tags: ['Auth'],
              summary: 'Login with email and password',
              responses: { '200': { description: 'OK' } },
            },
          },
          '/api/v1/bootstrap': {
            get: {
              tags: ['Bootstrap'],
              summary: '1-RTT cold start bootstrap',
              responses: { '200': { description: 'OK' } },
            },
          },
        },
        components: { schemas: {} },
      },
    })

    const authMount = await mountAt('/docs/auth')
    try {
      expect(authMount.host.textContent).toContain('/api/v1/auth/register')
      expect(authMount.host.textContent).toContain('/api/v1/auth/login')
      expect(authMount.host.textContent).toContain('/api/v1/auth/refresh')
    } finally {
      authMount.cleanup()
    }

    const apiMount = await mountAt('/docs/api')
    try {
      await new Promise((r) => setTimeout(r, 10))
      await nextTick()
      expect(apiMount.host.textContent).toContain('/api/v1/bootstrap')
      expect(apiMount.host.textContent).toContain('/api/v1/auth/login')

      const searchInput = apiMount.host.querySelector('input[aria-label="搜索 OpenAPI 接口"]') as HTMLInputElement
      searchInput.value = 'bootstrap'
      searchInput.dispatchEvent(new Event('input'))
      await nextTick()
      expect(apiMount.host.textContent).toContain('/api/v1/bootstrap')
      expect(apiMount.host.textContent).not.toContain('/api/v1/auth/login')
    } finally {
      apiMount.cleanup()
    }
  })

  it('validates safe internal redirects and rejects external URLs', () => {
    expect(resolveSafeRedirect('/my-tasks')).toBe('/my-tasks')
    expect(resolveSafeRedirect('/planning?tab=cycles')).toBe('/planning?tab=cycles')
    expect(resolveSafeRedirect('//evil.example/phish')).toBeNull()
    expect(resolveSafeRedirect('https://evil.example')).toBeNull()
    expect(resolveSafeRedirect('/login')).toBeNull()
  })
})
