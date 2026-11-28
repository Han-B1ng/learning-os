import { createRouter, createWebHistory } from 'vue-router'
import WorkbenchLayout from '@/layouts/WorkbenchLayout.vue'
import GraphBenchmarkView from '@/views/GraphBenchmarkView.vue'
import GraphView from '@/views/GraphView.vue'
import InboxView from '@/views/InboxView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: WorkbenchLayout,
      children: [
        {
          path: '',
          name: 'graph',
          component: GraphView,
        },
        {
          path: 'inbox',
          name: 'inbox',
          component: InboxView,
        },
        {
          path: 'dev/graph-benchmark',
          name: 'graph-benchmark',
          component: GraphBenchmarkView,
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})
