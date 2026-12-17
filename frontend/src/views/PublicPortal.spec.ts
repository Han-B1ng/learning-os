// @vitest-environment jsdom
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { apiClient } from '@/api/client'
import { clearPublicOpenApiCache } from '@/api/openapi'
import App from '@/App.vue'
import { resolveSafeRedirect } from '@/router'
import { clearBootstrapSnapshot } from '@/stores/bootstrapSnapshot'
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

async function mountAt(
  path: string,
  setupSession?: (store: ReturnType<typeof useOwnerSessionStore>) => void,
  useRootApp = false,
) {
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
  const app = createApp(useRootApp ? App : { template: '<RouterView />' })
  app.use(pinia)
  app.use(VueQueryPlugin, { queryClient: new QueryClient() })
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
  clearBootstrapSnapshot()
  clearPublicOpenApiCache()
})

afterEach(() => {
  clearBootstrapSnapshot()
  clearPublicOpenApiCache()
  apiClient.defaults.adapter = originalAdapter
})

describe('Public Landing Page, Invite Auth, and /docs Developer Portal', () => {
  it('renders WelcomeView on Frame 1 for unauthenticated guest visiting / even while checking session', async () => {
    // Hold bootstrap request pending so session stays in checking phase
    apiClient.defaults.adapter = () => new Promise(() => {})

    const { host, cleanup } = await mountAt(
      '/',
      (session) => {
        session.phase = 'checking'
      },
      true,
    )
    try {
      expect(host.textContent).toContain('Learning OS')
      expect(host.textContent).toContain('凭邀请码注册')
      expect(host.textContent).not.toContain('正在检查会话')
    } finally {
      cleanup()
    }
  })

  it('renders WelcomeView with interactive 3-column preview stages and docs/auth links', async () => {
    const { host, cleanup } = await mountAt('/welcome')
    try {
      expect(host.textContent).toContain('Learning OS')
      expect(host.textContent).toContain('凭邀请码注册')
      expect(host.textContent).toContain('开发者文档')

      const mcpTab = Array.from(host.querySelectorAll('button[role="tab"]')).find((btn) =>
        btn.textContent?.includes('AI MCP 联动'),
      ) as HTMLButtonElement | undefined
      expect(mcpTab).toBeTruthy()
      mcpTab?.click()
      await nextTick()
      expect(host.textContent).toContain('AI Agent 原生协作')
    } finally {
      cleanup()
    }
  })

  it('renders /login form immediately during checking phase with password visibility toggle', async () => {
    const { host, cleanup } = await mountAt('/login', (session) => {
      session.phase = 'checking'
    })
    try {
      const emailInput = host.querySelector('#auth-email') as HTMLInputElement | null
      const passwordInput = host.querySelector('#auth-password') as HTMLInputElement | null
      const eyeBtn = host.querySelector('button[aria-label="显示密码"]') as HTMLButtonElement | null

      expect(emailInput).not.toBeNull()
      expect(passwordInput?.type).toBe('password')
      expect(eyeBtn).not.toBeNull()
      expect(host.textContent).not.toContain('正在检查会话')

      eyeBtn?.click()
      await nextTick()
      expect(passwordInput?.type).toBe('text')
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
      expect(host.textContent).toContain('受邀加入 Learning OS')
      expect(host.textContent).toContain('已自动预填')
      expect(host.textContent).toContain('注册并进入工作台')
    } finally {
      cleanup()
    }
  })

  it('supports /docs global search across chapters, MCP tools, and OpenAPI endpoints', async () => {
    apiClient.defaults.adapter = async (config) => ({
      config,
      status: 200,
      statusText: '200',
      headers: {},
      data: {
        openapi: '3.0.1',
        info: { title: 'Learning OS API', version: '3.2.0' },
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

    const { host, router, cleanup } = await mountAt('/docs/auth')
    try {
      await new Promise((r) => setTimeout(r, 10))
      await nextTick()

      expect(host.textContent).toContain('/api/v1/auth/register')
      expect(host.textContent).toContain('/api/v1/auth/login')
      expect(host.textContent).toContain('TypeScript (fetch)')

      // Search for MCP tool capture_inbox
      const globalSearch = host.querySelector('input[aria-label="搜索开发者文档"]') as HTMLInputElement
      expect(globalSearch).not.toBeNull()
      globalSearch.value = 'capture_inbox'
      globalSearch.dispatchEvent(new Event('input'))
      await nextTick()
      expect(host.textContent).toContain('MCP 工具')
      expect(host.textContent).toContain('capture_inbox')

      // Search for OpenAPI endpoint bootstrap and click to navigate to /docs/api & expand
      globalSearch.value = 'bootstrap'
      globalSearch.dispatchEvent(new Event('input'))
      await nextTick()

      const bootstrapOption = Array.from(host.querySelectorAll('button[role="option"]')).find(
        (btn) => btn.querySelector('.docs-search-item-title')?.textContent?.trim() === 'GET /api/v1/bootstrap',
      ) as HTMLButtonElement | undefined
      expect(bootstrapOption).toBeTruthy()
      bootstrapOption?.click()
      await new Promise((r) => setTimeout(r, 10))
      await nextTick()

      expect(router.currentRoute.value.path).toBe('/docs/api')
      expect(host.textContent).toContain('/api/v1/bootstrap')
      expect(host.textContent).toContain('请求代码示例')
    } finally {
      cleanup()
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
