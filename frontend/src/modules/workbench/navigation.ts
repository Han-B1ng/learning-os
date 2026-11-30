import { Activity, Grid2X2, Inbox, ListChecks, MoreHorizontal, Network, Zap } from 'lucide-vue-next'
import type { ThemePreference } from '@/stores/workbench'

export const personalNavigation = [
  { name: 'graph', to: '/', label: '知识图谱', icon: Network },
  { name: 'inbox', to: '/inbox', label: '收件箱', icon: Inbox },
  { name: 'my-tasks', to: '/my-tasks', label: '我的任务', icon: ListChecks },
  { name: 'activity', to: '/activity', label: '活动', icon: Activity },
]

export const workspaceNavigation = {
  dashboard: { name: 'dashboard', to: '/dashboard', label: '仪表盘', icon: Grid2X2 },
  ai: { name: 'ai-connections', to: '/settings/ai-connections', label: 'AI 连接', icon: Zap },
  trash: { name: 'trash', to: '/trash', label: '回收站', icon: MoreHorizontal },
}

export const themeOptions: { value: ThemePreference; label: string }[] = [
  { value: 'light', label: 'Light' },
  { value: 'dark', label: 'Dark' },
  { value: 'system', label: 'System' },
]
