import { Activity, CalendarRange, Grid2X2, Inbox, ListChecks, Network, Settings, Trash2, Zap } from 'lucide-vue-next'
import type { InjectionKey } from 'vue'
import type { ThemePreference } from '@/stores/workbench'

export const personalNavigation = [
  { name: 'graph', to: '/', label: '知识图谱', icon: Network },
  { name: 'inbox', to: '/inbox', label: '收件箱', icon: Inbox },
  { name: 'my-tasks', to: '/my-tasks', label: '我的任务', icon: ListChecks },
  { name: 'activity', to: '/activity', label: '活动', icon: Activity },
]

export const workspaceNavigation = {
  dashboard: { name: 'dashboard', to: '/dashboard', label: '仪表盘', icon: Grid2X2 },
  planning: { name: 'planning', to: '/planning', label: '规划与复习', icon: CalendarRange },
  ai: { name: 'ai-connections', to: '/settings/ai-connections', label: 'AI 连接', icon: Zap },
  trash: { name: 'trash', to: '/trash', label: '回收站', icon: Trash2 },
  settings: { name: 'settings', to: '/settings', label: '设置', icon: Settings },
}

export const themeOptions: { value: ThemePreference; label: string }[] = [
  { value: 'light', label: '浅色' },
  { value: 'dark', label: '深色' },
  { value: 'system', label: '跟随系统' },
]

export const openWorkspaceCreateKey: InjectionKey<() => void> = Symbol('workspace create')
