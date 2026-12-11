// @vitest-environment jsdom
import { VueQueryPlugin, QueryClient } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import WorkspaceSwitcher from '@/modules/workspace/WorkspaceSwitcher.vue'
import { getLastWorkbenchPath, router as appRouter, setLastWorkbenchPath } from '@/router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import SidebarAccountFooter from './SidebarAccountFooter.vue'

let activeApp: App | null = null
let host: HTMLDivElement | null = null

function makeTestRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/settings/:section?', component: { template: '<div />' } },
    ],
  })
}

beforeEach(() => {
  setActivePinia(createPinia())
  host = document.createElement('div')
  document.body.appendChild(host)
})

afterEach(() => {
  activeApp?.unmount()
  activeApp = null
  host?.remove()
  host = null
})

describe('sidebar account footer, pure workspace switcher, and standalone settings routes', () => {
  it('mounts settings as standalone top-level routes outside WorkbenchLayout', () => {
    const rootRoute = appRouter.options.routes.find((r) => r.path === '/')
    const childPaths = (rootRoute?.children ?? []).map((c) => c.path)
    expect(childPaths).not.toContain('settings/:section?')
    expect(childPaths).not.toContain('settings/ai-connections')

    const topPaths = appRouter.options.routes.map((r) => r.path)
    expect(topPaths).toContain('/settings/:section?')
    expect(topPaths).toContain('/settings/ai-connections')

    setLastWorkbenchPath('/inbox')
    expect(getLastWorkbenchPath()).toBe('/inbox')
    setLastWorkbenchPath('/settings/account')
    expect(getLastWorkbenchPath()).toBe('/inbox')
  })

  it('keeps WorkspaceSwitcher strictly focused on workspace switching and creation', async () => {
    const queryClient = new QueryClient()
    const workspace = {
      id: 'ws-1',
      ownerUserId: 'u-1',
      name: 'AI Research',
      icon: 'book',
      issuePrefix: 'AIR',
      nextTaskNumber: 1,
      version: 0,
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
    }
    activeApp = createApp(WorkspaceSwitcher, {
      workspaces: [workspace],
      activeWorkspace: workspace,
    })
    activeApp.use(VueQueryPlugin, { queryClient })
    activeApp.mount(host!)
    await nextTick()

    const text = host!.textContent ?? ''
    expect(text).toContain('AI Research')
    expect(text).toContain('AIR')
    expect(text).toContain('新建空间')
    expect(text).not.toContain('退出登录')
    expect(text).not.toContain('账号与安全')
    expect(text).not.toContain('Backend API')
  })

  it('renders account info, admin badge, and standalone settings button in SidebarAccountFooter', async () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    const session = useOwnerSessionStore()
    session.user = {
      id: 'u-1',
      email: 'admin@learningos.local',
      displayName: 'Han Admin',
      systemRole: 'admin',
    }
    const testRouter = makeTestRouter()
    await testRouter.push('/')
    await testRouter.isReady()

    activeApp = createApp(SidebarAccountFooter)
    activeApp.use(pinia)
    activeApp.use(testRouter)
    activeApp.mount(host!)
    await nextTick()

    const text = host!.textContent ?? ''
    expect(text).toContain('Han Admin')
    expect(text).toContain('Admin')
    expect(text).toContain('账号与安全')
    expect(text).toContain('用户与邀请管理')
    expect(text).toContain('退出登录 / 切换账号')

    const settingsLink = host!.querySelector<HTMLAnchorElement>('a[aria-label="打开设置"]')
    expect(settingsLink).not.toBeNull()
    expect(settingsLink?.getAttribute('href')).toBe('/settings')
  })
})
