// @vitest-environment jsdom
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { apiClient } from '@/api/client'
import { clearPublicOpenApiCache } from '@/api/openapi'
import { queryKeys } from '@/api/queries'
import App from '@/App.vue'
import { resolveSafeRedirect } from '@/router'
import { clearBootstrapSnapshot } from '@/stores/bootstrapSnapshot'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { usePortalLocale } from '@/modules/portal/composables/usePortalLocale'
import AuthView from './AuthView.vue'
import DashboardView from './DashboardView.vue'
import DocsView from './DocsView.vue'
import WelcomeView from './WelcomeView.vue'
import { useWorkbenchStore } from '@/stores/workbench'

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
  usePortalLocale().setLocale('zh')
})

afterEach(() => {
  clearBootstrapSnapshot()
  clearPublicOpenApiCache()
  usePortalLocale().setLocale('zh')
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

  it('renders WelcomeView with 1:1 interactive workbench showcase stages and MCP client tabs', async () => {
    const { host, cleanup } = await mountAt('/welcome')
    try {
      expect(host.textContent).toContain('Learning OS')
      expect(host.textContent).toContain('V3.7')
      expect(host.textContent).toContain('凭邀请码注册')
      expect(host.textContent).toContain('开发者文档')

      const findTab = (label: string) =>
        Array.from(host.querySelectorAll('button[role="tab"]')).find((btn) =>
          btn.textContent?.includes(label),
        ) as HTMLButtonElement | undefined

      // Stage 02 (default): clicking SVG graph node updates right inspector
      const lsmNode = host.querySelector('[aria-label="选中图谱节点 LSM-Tree 存储引擎"]') as SVGGElement | null
      expect(lsmNode).not.toBeNull()
      lsmNode?.dispatchEvent(new MouseEvent('click', { bubbles: true }))
      await nextTick()
      expect(host.textContent).toContain('Leveled Compaction')

      // Stage 01: QuickCapture adds item live, triage removes item
      findTab('全局捕获')?.click()
      await nextTick()
      const capInput = host.querySelector('input[aria-label="快速捕获演示输入框"]') as HTMLInputElement | null
      expect(capInput).not.toBeNull()
      capInput!.value = '验证 Paxos 多数派交集性质'
      capInput!.dispatchEvent(new Event('input'))
      capInput!.closest('form')?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
      await nextTick()
      expect(host.textContent).toContain('INB-15')
      expect(host.textContent).toContain('验证 Paxos 多数派交集性质')

      // Stage 03: Clicking task completion circle updates cycle progress percentage live
      findTab('周期里程碑')?.click()
      await nextTick()
      expect(host.textContent).toContain('75%')
      const toggleBtn = host.querySelector('button[aria-label="切换任务 SYS-14 完成状态"]') as HTMLButtonElement | null
      expect(toggleBtn).not.toBeNull()
      toggleBtn?.click()
      await nextTick()
      expect(host.textContent).toContain('88%')

      // Stage 04: Switching Feynman mastery updates next review schedule
      findTab('费曼复述')?.click()
      await nextTick()
      const fuzzyBtn = Array.from(host.querySelectorAll('.pws-mastery-btn')).find((b) =>
        b.textContent?.includes('Fuzzy'),
      ) as HTMLButtonElement | undefined
      expect(fuzzyBtn).toBeTruthy()
      fuzzyBtn?.click()
      await nextTick()
      expect(host.textContent).toContain('2026-12-24')

      // Stage 05: Simulating AI MCP write triggers live SSE sync toast
      findTab('AI MCP 联动')?.click()
      await nextTick()
      expect(host.textContent).toContain('AI Agent 原生协作')
      const simBtn = Array.from(host.querySelectorAll('button')).find((b) =>
        b.textContent?.includes('模拟 AI 写入'),
      ) as HTMLButtonElement | undefined
      expect(simBtn).toBeTruthy()
      simBtn?.click()
      await nextTick()
      expect(host.textContent).toContain('AI 已同步更新 · SSE')

      // Chapter 02 MCP config switcher
      findTab('Cursor & Windsurf')?.click()
      await nextTick()
      expect(host.textContent).toContain('"mcpServers"')
    } finally {
      cleanup()
    }
  })

  it('toggles /welcome between ZH and EN via the topbar locale button and persists to localStorage', async () => {
    const { host, cleanup } = await mountAt('/welcome')
    try {
      const toggleBtn = host.querySelector<HTMLButtonElement>('[data-testid="portal-locale-toggle"]')
      expect(toggleBtn).not.toBeNull()

      // Default ZH copy
      expect(host.querySelector('.lp-hero-title')?.textContent).toContain('把每一次灵光乍现')
      expect(host.querySelector('.b3d-title')?.textContent).toBe('新一代学习操作系统')
      expect(host.textContent).toContain('一行命令，直连原生 MCP 端点')
      expect(host.textContent).toContain('开始构建你的长期学习操作系统')

      // Switch to EN
      toggleBtn!.click()
      await nextTick()

      expect(window.localStorage.getItem('learning-os-portal-locale')).toBe('en')
      expect(host.querySelector('.lp-hero-title')?.textContent).toContain('Turn fleeting insights')
      expect(host.querySelector('.b3d-title')?.textContent).toBe('The new Learning OS')
      expect(host.textContent).toContain('Connect in one line')
      expect(host.textContent).toContain('Zero-trust engineering baseline')
      expect(host.textContent).toContain('Build your personal learning OS')
      expect(host.textContent).toContain('Join with Invite')

      // Switch back to ZH
      toggleBtn!.click()
      await nextTick()

      expect(window.localStorage.getItem('learning-os-portal-locale')).toBe('zh')
      expect(host.querySelector('.lp-hero-title')?.textContent).toContain('把每一次灵光乍现')
    } finally {
      cleanup()
    }
  })

  it('renders DashboardView immediately from cached tasks/tree without blocking on pending graph query', async () => {
    apiClient.defaults.adapter = () => new Promise(() => {})

    const pinia = createPinia()
    setActivePinia(pinia)
    const wb = useWorkbenchStore()
    wb.setActiveWorkspaceId('ws-demo')

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    queryClient.setQueryData(queryKeys.tree('ws-demo'), [
      {
        id: 'node-1',
        workspaceId: 'ws-demo',
        parentId: null,
        name: '分布式系统',
        icon: null,
        sortOrder: 0,
        version: 1,
        createdAt: '2026-12-01T00:00:00Z',
        updatedAt: '2026-12-15T00:00:00Z',
        children: [],
      },
    ])
    queryClient.setQueryData([...queryKeys.statuses('ws-demo'), 'all'], [
      { id: 'st-done', workspaceId: 'ws-demo', name: '已完成', category: 'done', color: 'green', sortOrder: 1 },
      { id: 'st-prog', workspaceId: 'ws-demo', name: '进行中', category: 'in_progress', color: 'blue', sortOrder: 2 },
    ])
    queryClient.setQueryData(queryKeys.tasks('ws-demo', { includeInbox: false }), [
      {
        id: 't-1',
        workspaceId: 'ws-demo',
        nodeId: 'node-1',
        parentTaskId: null,
        statusId: 'st-done',
        identifier: 'SYS-1',
        title: '完成 Raft 心跳机制',
        priority: 'high',
        dueDate: null,
        archivedAt: null,
        blockedByTaskIds: [],
        version: 1,
        createdAt: '2026-12-10T00:00:00Z',
        updatedAt: '2026-12-15T00:00:00Z',
      },
      {
        id: 't-2',
        workspaceId: 'ws-demo',
        nodeId: 'node-1',
        parentTaskId: null,
        statusId: 'st-prog',
        identifier: 'SYS-2',
        title: '推导 Figure 8 安全性',
        priority: 'high',
        dueDate: null,
        archivedAt: null,
        blockedByTaskIds: [],
        version: 1,
        createdAt: '2026-12-11T00:00:00Z',
        updatedAt: '2026-12-16T00:00:00Z',
      },
    ])

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', name: 'dashboard', component: DashboardView },
        { path: '/planning', name: 'planning', component: { template: '<div />' } },
        { path: '/nodes/:nodeId', name: 'node', component: { template: '<div />' } },
      ],
    })
    await router.push('/')
    await router.isReady()

    const host = document.createElement('div')
    document.body.appendChild(host)
    const app = createApp(DashboardView)
    app.use(pinia)
    app.use(VueQueryPlugin, { queryClient })
    app.use(router)
    app.mount(host)
    await nextTick()

    try {
      expect(host.textContent).not.toContain('正在加载仪表盘')
      expect(host.textContent).toContain('总体推进')
      expect(host.textContent).toContain('分布式系统')
      expect(host.textContent).toContain('推导 Figure 8 安全性')
    } finally {
      app.unmount()
      host.remove()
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

  it('shows MCP tooling and lets guests preview and copy the official Skill', async () => {
    const markdown = '---\nname: learning-os\n---\n# Learning OS'
    apiClient.defaults.adapter = async (config) => ({
      config,
      status: 200,
      statusText: 'OK',
      headers: {},
      data: config.url === '/api/v1/mcp/skill.md'
        ? markdown
        : { openapi: '3.0.1', info: { title: 'Learning OS API' }, paths: {} },
    })
    const writeText = vi.fn().mockResolvedValue(undefined)
    const original = Object.getOwnPropertyDescriptor(navigator, 'clipboard')
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } })

    const { host, cleanup } = await mountAt('/docs/mcp')
    try {
      const skill = host.querySelector('#mcp-skill')!
      for (const directory of ['.claude/skills', '.agents/skills', '.cursor/skills']) {
        expect(skill.textContent).toContain(`${directory}/learning-os`)
      }
      for (const tool of ['search_knowledge', 'batch_get_knowledge', 'quick_record', 'append_content', 'link_knowledge']) {
        expect(host.querySelector(`#mcp-tool-${tool}`)).toBeTruthy()
      }

      const button = (label: string) => Array.from(skill.querySelectorAll('button')).find(
        (element) => element.textContent?.trim() === label,
      )!
      button('在线预览 SKILL.md').click()
      await vi.waitFor(() => expect(skill.textContent).toContain(markdown))
      button('复制 SKILL.md').click()
      await vi.waitFor(() => expect(skill.textContent).toContain('已复制 SKILL.md'))
      expect(writeText).toHaveBeenCalledWith(markdown)
    } finally {
      cleanup()
      if (original) Object.defineProperty(navigator, 'clipboard', original)
      else Reflect.deleteProperty(navigator, 'clipboard')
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
