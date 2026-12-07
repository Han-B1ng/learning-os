import {
  BookOpen, Box, Brain, Code, Cpu, Database, Flame, FlaskConical,
  Globe, Layers, ListChecks, Network, Star, Terminal,
} from 'lucide-vue-next'

export const iconCatalog = {
  layers: Layers, box: Box, database: Database, code: Code, globe: Globe, flame: Flame,
  cpu: Cpu, book: BookOpen, tasks: ListChecks, star: Star,
  brain: Brain, flask: FlaskConical, network: Network, terminal: Terminal,
}
export type IconKey = keyof typeof iconCatalog

export const iconColors = {
  indigo: { label: '靛蓝', light: '#505bc2', dark: '#a5adff' },
  amber: { label: '琥珀', light: '#946013', dark: '#edbd68' },
  emerald: { label: '翡翠', light: '#087855', dark: '#68cea7' },
  sky: { label: '天蓝', light: '#176c9e', dark: '#7ac4f4' },
  rose: { label: '玫瑰', light: '#ae3a5b', dark: '#f198ae' },
  violet: { label: '紫罗兰', light: '#7449ae', dark: '#c4a5f1' },
}
export type IconColorKey = keyof typeof iconColors
export const iconColorKeys = Object.keys(iconColors) as IconColorKey[]
export const iconKeys = Object.keys(iconCatalog) as IconKey[]

const iconLabels: Record<IconKey, string> = {
  layers: '图层', box: '立方体', database: '数据库', code: '代码', globe: '地球', flame: '火焰',
  cpu: '芯片', book: '书本', tasks: '清单', star: '星标',
  brain: '大脑', flask: '实验', network: '网络', terminal: '终端',
}
export { iconLabels }

export function parseIcon(value: string | null | undefined, fallback: IconKey = 'layers') {
  const parts = value?.trim().split(':') ?? []
  const key = parts.length === 2 ? parts[1] : parts[0]
  const colorKey = parts.length === 2 && Object.hasOwn(iconColors, parts[0] ?? '')
    ? parts[0] as IconColorKey
    : null
  return { iconKey: key && Object.hasOwn(iconCatalog, key) ? key as IconKey : fallback, colorKey }
}

export function iconColorValue(color: IconColorKey | null, fallback = 'var(--accent)') {
  return color ? `light-dark(${iconColors[color].light}, ${iconColors[color].dark})` : fallback
}

export function encodeIcon(color: IconColorKey, icon: IconKey) {
  return `${color}:${icon}`
}
