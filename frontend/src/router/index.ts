import { createRouter, createWebHistory } from 'vue-router'
import WorkbenchLayout from '@/layouts/WorkbenchLayout.vue'
import InboxView from '@/views/InboxView.vue'

const workbenchSection = () => import('@/views/WorkbenchSectionView.vue')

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
        { path: 'activity', name: 'activity', component: workbenchSection, meta: { title: '活动' } },
        { path: 'dashboard', name: 'dashboard', component: () => import('@/views/DashboardView.vue'), meta: { title: '仪表盘' } },
        { path: 'nodes/:nodeId', name: 'node', component: () => import('@/views/NodeWorkspaceView.vue'), meta: { title: '知识板块' } },
        { path: 'views/:viewId', name: 'saved-view', component: () => import('@/views/SavedViewPage.vue'), meta: { title: '视图' } },
        { path: 'trash', name: 'trash', component: workbenchSection, meta: { title: '回收站' } },
        { path: 'settings/ai-connections', name: 'ai-connections', component: workbenchSection, meta: { title: 'AI 连接' } },
        {
          path: 'dev/graph-benchmark',
          name: 'graph-benchmark',
          component: () => import('@/views/GraphBenchmarkView.vue'),
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})
