import {
  BookOpen, Box, Brain, Code2, Cpu, Database, Flame,
  FlaskConical, Globe, Layers, ListChecks, Network, Star, Terminal,
} from 'lucide-vue-next'

export const nodeColors = [
  { key: 'indigo', name: 'Indigo', ink: '#818cf8' },
  { key: 'amber', name: 'Amber', ink: '#e8b552' },
  { key: 'emerald', name: 'Emerald', ink: '#4fc99d' },
  { key: 'sky', name: 'Sky', ink: '#64b5ee' },
  { key: 'rose', name: 'Rose', ink: '#ee839c' },
  { key: 'violet', name: 'Violet', ink: '#aa91f3' },
] as const

export const nodeIcons = [
  { key: 'box', label: '立方体', icon: Box },
  { key: 'book', label: '书本', icon: BookOpen },
  { key: 'brain', label: '大脑', icon: Brain },
  { key: 'code', label: '代码', icon: Code2 },
  { key: 'database', label: '数据库', icon: Database },
  { key: 'flask', label: '实验', icon: FlaskConical },
  { key: 'globe', label: '地球', icon: Globe },
  { key: 'layers', label: '层级', icon: Layers },
  { key: 'network', label: '网络', icon: Network },
  { key: 'terminal', label: '终端', icon: Terminal },
  { key: 'cpu', label: '芯片', icon: Cpu },
  { key: 'flame', label: '火焰', icon: Flame },
  { key: 'tasks', label: '清单', icon: ListChecks },
  { key: 'star', label: '星标', icon: Star },
] as const

export function nodeAppearance(value?: string | null) {
  const [first, second] = (value ?? '').split(':')
  return {
    color: nodeColors.find((item) => item.key === first),
    glyph: nodeIcons.find((item) => item.key === (second ?? first)) ?? nodeIcons[0],
  }
}
