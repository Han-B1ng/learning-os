import { createRouter, createWebHistory, START_LOCATION } from 'vue-router'
import WorkbenchLayout from '@/layouts/WorkbenchLayout.vue'
import InboxView from '@/views/InboxView.vue'
import { readDefaultHome } from '@/stores/workbench'
import { routeLoaders } from './routeLoaders'

const NON_WORKBENCH_PREFIXES = ['/settings', '/welcome', '/login', '/register', '/docs']

let lastWorkbenchPath = '/'

function isWorkbenchPath(path: string): boolean {
  return Boolean(path) && !NON_WORKBENCH_PREFIXES.some((prefix) => path === prefix || path.startsWith(`${prefix}/`))
}

export function getLastWorkbenchPath(): string {
  return lastWorkbenchPath || readDefaultHome()
}

export function setLastWorkbenchPath(path: string) {
  if (isWorkbenchPath(path)) {
    lastWorkbenchPath = path
  }
}

export function resolveSafeRedirect(raw: unknown): string | null {
  if (typeof raw !== 'string') return null
  const trimmed = raw.trim()
  if (!trimmed.startsWith('/') || trimmed.startsWith('//')) return null
  if (trimmed === '/login' || trimmed === '/register' || trimmed.startsWith('/login?') || trimmed.startsWith('/register?')) {
    return null
  }
  return trimmed
}

export const router = createRouter({
  history: createWebHistory(),
  scrollBehavior(to, _from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.hash) return { el: to.hash, behavior: 'smooth' }
    return { top: 0 }
  },
  routes: [
    {
      path: '/welcome',
      name: 'welcome',
      component: routeLoaders.welcome,
      meta: { public: true, title: 'Learning OS · 个人学习操作系统' },
    },
    {
      path: '/login',
      name: 'login',
      component: routeLoaders.auth,
      meta: { public: true, authMode: 'login', title: '登录 · Learning OS' },
    },
    {
      path: '/register',
      name: 'register',
      component: routeLoaders.auth,
      meta: { public: true, authMode: 'register', title: '邀请码注册 · Learning OS' },
    },
    {
      path: '/docs/:section?',
      name: 'docs',
      component: routeLoaders.docs,
      meta: { public: true, title: '开发者文档 · Learning OS' },
    },
    {
      path: '/',
      component: WorkbenchLayout,
      children: [
        { path: '', name: 'graph', component: routeLoaders.graph },
        { path: 'inbox', name: 'inbox', component: InboxView },
        { path: 'my-tasks', name: 'my-tasks', component: routeLoaders['my-tasks'], meta: { title: '我的任务' } },
        { path: 'activity', name: 'activity', component: routeLoaders.activity, meta: { title: '活动' } },
        { path: 'dashboard', name: 'dashboard', component: routeLoaders.dashboard, meta: { title: '仪表盘' } },
        { path: 'planning', alias: '/w/:workspaceId/planning', name: 'planning', component: routeLoaders.planning, meta: { title: '规划与复习' } },
        { path: 'nodes/:nodeId', name: 'node', component: routeLoaders.node, meta: { title: '知识板块' } },
        { path: 'views/:viewId', name: 'saved-view', component: routeLoaders['saved-view'], meta: { title: '视图' } },
        { path: 'trash', name: 'trash', component: routeLoaders.trash, meta: { title: '回收站' } },
        {
          path: 'dev/graph-benchmark',
          name: 'graph-benchmark',
          component: routeLoaders['graph-benchmark'],
        },
      ],
    },
    { path: '/settings/ai-connections', name: 'ai-connections', component: routeLoaders.settings, meta: { title: '设置', section: 'ai-connections' } },
    { path: '/settings/:section?', name: 'settings', component: routeLoaders.settings, meta: { title: '设置' } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to, from) => {
  if (from !== START_LOCATION && isWorkbenchPath(from.path)) {
    setLastWorkbenchPath(from.fullPath)
  }
  if (isWorkbenchPath(to.path)) {
    setLastWorkbenchPath(to.fullPath)
  }
})
