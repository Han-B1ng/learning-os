import { iconColorValue, type IconColorKey } from '@/modules/workbench/iconCatalog'
import type { GraphColorKey } from '@/api/types'

export const treeColorLabels: Record<GraphColorKey, string> = {
  blue: '进行中',
  yellow: '待验收',
  green: '全部完成',
  purple: '部分完成',
  gray: '空或未开始',
}

export function treeIconColor(color: GraphColorKey, custom: IconColorKey | null) {
  return iconColorValue(custom, `var(--status-${color})`)
}
