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
      fill: '#2563eb',
      stroke: '#1d4ed8',
      badgeBg: '#e4ecfc',
      badgeText: '#1e40af',
    },
    dark: {
      fill: '#93c5fd',
      stroke: '#bfdbfe',
      badgeBg: '#182436',
      badgeText: '#dbeafe',
    },
  },
  yellow: {
    key: 'yellow',
    label: '待验收',
    shortBadge: '待验收',
    symbol: '◐',
    description: '无进行中任务，子树内存在待验收（Review）任务',
    light: {
      fill: '#b45309',
      stroke: '#92400e',
      badgeBg: '#f9ecd6',
      badgeText: '#92400e',
    },
    dark: {
      fill: '#fbbf24',
      stroke: '#fde68a',
      badgeBg: '#2e2310',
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
      fill: '#059669',
      stroke: '#047857',
      badgeBg: '#dff4ec',
      badgeText: '#065f46',
    },
    dark: {
      fill: '#34d399',
      stroke: '#6ee7b7',
      badgeBg: '#122921',
      badgeText: '#a7f3d0',
    },
  },
  purple: {
    key: 'purple',
    label: '部分完成',
    shortBadge: '部分完成',
    symbol: '◑',
    description: '无进行中或待验收任务，且已有部分有效任务完成',
    light: {
      fill: '#6d28d9',
      stroke: '#5b21b6',
      badgeBg: '#ece7fa',
      badgeText: '#5b21b6',
    },
    dark: {
      fill: '#c4b5fd',
      stroke: '#ddd6fe',
      badgeBg: '#241c38',
      badgeText: '#ede9fe',
    },
  },
  gray: {
    key: 'gray',
    label: '未开始 / 空',
    shortBadge: '未开始',
    symbol: '○',
    description: '子树内尚无有效任务，或尚未有任务进入执行/完成',
    light: {
      fill: '#666970',
      stroke: '#464950',
      badgeBg: '#edece8',
      badgeText: '#3a3d44',
    },
    dark: {
      fill: '#8b8d96',
      stroke: '#a3a5ad',
      badgeBg: '#1c1e24',
      badgeText: '#d0d2d9',
    },
  },
}

export const GRAPH_STATUS_ORDER: GraphColorKey[] = ['blue', 'yellow', 'green', 'purple', 'gray']
