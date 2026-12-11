import { createRouter, createWebHistory, START_LOCATION } from 'vue-router'
import WorkbenchLayout from '@/layouts/WorkbenchLayout.vue'
import InboxView from '@/views/InboxView.vue'

import { readDefaultHome } from '@/stores/workbench'

const settingsView = () => import('@/views/SettingsView.vue')
const activityTrashView = () => import('@/views/ActivityTrashView.vue')

let lastWorkbenchPath = '/'

export function getLastWorkbenchPath(): string {
  return lastWorkbenchPath || readDefaultHome()
}

export function setLastWorkbenchPath(path: string) {
  if (path && !path.startsWith('/settings')) {
    lastWorkbenchPath = path
  }
}

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: WorkbenchLayout,
      children: [
        { path: '', name: 'graph', component: () => import('@/views/GraphView.vue') },
        { path: 'inbox', name: 'inbox', component: InboxView },
        { path: 'my-tasks', name: 'my-tasks', component: () => import('@/views/MyTasksView.vue'), meta: { title: '我的任务' } },
        { path: 'activity', name: 'activity', component: activityTrashView, meta: { title: '活动' } },
        { path: 'dashboard', name: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '仪表盘' } },
        { path: 'planning', alias: '/w/:workspaceId/planning', name: 'planning', component: () => import('@/views/PlanningView.vue'), meta: { title: '规划与复习' } },
        { path: 'nodes/:nodeId', name: 'node', component: () => import('@/views/NodeWorkspaceView.vue'), meta: { title: '知识板块' } },
        { path: 'views/:viewId', name: 'saved-view', component: () => import('@/views/SavedViewPage.vue'), meta: { title: '视图' } },
        { path: 'trash', name: 'trash', component: () => import('@/views/TrashView.vue'), meta: { title: '回收站' } },
        {
          path: 'dev/graph-benchmark',
          name: 'graph-benchmark',
          component: () => import('@/views/GraphBenchmarkView.vue'),
        },
      ],
    },
    { path: '/settings/ai-connections', name: 'ai-connections', component: settingsView, meta: { title: '设置', section: 'ai-connections' } },
    { path: '/settings/:section?', name: 'settings', component: settingsView, meta: { title: '设置' } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to, from) => {
  if (from !== START_LOCATION && !from.path.startsWith('/settings')) {
    setLastWorkbenchPath(from.fullPath)
  }
  if (!to.path.startsWith('/settings')) {
    setLastWorkbenchPath(to.fullPath)
  }
  if (from !== START_LOCATION || to.fullPath !== '/') return
  const home = readDefaultHome()
  if (home !== '/') return { path: home, replace: true }
})
