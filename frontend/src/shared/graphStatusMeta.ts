import type { GraphColorKey } from '@/api/types'

export interface GraphStatusVisual {
  key: GraphColorKey
  label: string
  shortBadge: string
  symbol: string
  description: string
  light: {
    fill: string
    stroke: string
    badgeBg: string
    badgeText: string
  }
  dark: {
    fill: string
    stroke: string
    badgeBg: string
    badgeText: string
  }
}

export const GRAPH_STATUS_META: Record<GraphColorKey, GraphStatusVisual> = {
  blue: {
    key: 'blue',
    label: '进行中',
    shortBadge: '进行中',
    symbol: '●',
    description: '子树内存在至少 1 个进行中（In Progress）任务',
    light: {
      fill: '#3b82f6',
      stroke: '#1d4ed8',
      badgeBg: '#dbeafe',
      badgeText: '#1e40af',
    },
    dark: {
      fill: '#60a5fa',
      stroke: '#93c5fd',
      badgeBg: '#1e3a5f',
      badgeText: '#bfdbfe',
    },
  },
  yellow: {
    key: 'yellow',
    label: '待验收',
    shortBadge: '待验收',
    symbol: '◐',
    description: '无进行中任务，子树内存在待验收（Review）任务',
    light: {
      fill: '#f59e0b',
      stroke: '#b45309',
      badgeBg: '#fef3c7',
      badgeText: '#92400e',
    },
    dark: {
      fill: '#fbbf24',
      stroke: '#fde68a',
      badgeBg: '#453013',
      badgeText: '#fde68a',
    },
  },
  green: {
    key: 'green',
    label: '全部完成',
    shortBadge: '已完成',
    symbol: '✓',
    description: '子树有效任务非空且全部完成（含 Backlog 时不会显示为绿色）',
    light: {
      fill: '#22c55e',
      stroke: '#15803d',
      badgeBg: '#dcfce7',
      badgeText: '#166534',
    },
    dark: {
      fill: '#4ade80',
      stroke: '#86efac',
      badgeBg: '#153b25',
      badgeText: '#bbf7d0',
    },
  },
  purple: {
    key: 'purple',
    label: '部分完成',
    shortBadge: '部分完成',
    symbol: '◑',
    description: '无进行中或待验收任务，且已有部分有效任务完成',
    light: {
      fill: '#8b5cf6',
      stroke: '#6d28d9',
      badgeBg: '#ede9fe',
      badgeText: '#5b21b6',
    },
    dark: {
      fill: '#a78bfa',
      stroke: '#c4b5fd',
      badgeBg: '#2e1f54',
      badgeText: '#ddd6fe',
    },
  },
  gray: {
    key: 'gray',
    label: '未开始 / 空',
    shortBadge: '未开始',
    symbol: '○',
    description: '子树内尚无有效任务，或尚未有任务进入执行/完成',
    light: {
      fill: '#94a3b8',
      stroke: '#475569',
      badgeBg: '#f1f5f9',
      badgeText: '#334155',
    },
    dark: {
      fill: '#64748b',
      stroke: '#94a3b8',
      badgeBg: '#252b38',
      badgeText: '#cbd5e1',
    },
  },
}

export const GRAPH_STATUS_ORDER: GraphColorKey[] = ['blue', 'yellow', 'green', 'purple', 'gray']
