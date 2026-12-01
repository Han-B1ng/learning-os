import type { GraphNodeResponse } from '@/api/types'

type Counts = Pick<GraphNodeResponse, 'effectiveTaskCount' | 'doneCount' | 'inProgressCount' | 'reviewCount' | 'todoCount' | 'backlogCount'>

export function totalNodeProgress(nodes: Counts[]): Counts {
  const total: Counts = { effectiveTaskCount: 0, doneCount: 0, inProgressCount: 0, reviewCount: 0, todoCount: 0, backlogCount: 0 }
  for (const node of nodes) {
    total.effectiveTaskCount += node.effectiveTaskCount
    total.doneCount += node.doneCount
    total.inProgressCount += node.inProgressCount
    total.reviewCount += node.reviewCount
    total.todoCount += node.todoCount
    total.backlogCount += node.backlogCount
  }
  return total
}

export function progressSegments(counts: Counts) {
  return [
    { key: 'done', label: '已完成', count: counts.doneCount, color: 'var(--status-green)' },
    { key: 'in_progress', label: '进行中', count: counts.inProgressCount, color: 'var(--status-blue)' },
    { key: 'review', label: '待验收', count: counts.reviewCount, color: 'var(--status-yellow)' },
    { key: 'todo', label: '待办', count: counts.todoCount, color: 'var(--status-purple)' },
    { key: 'backlog', label: '待整理', count: counts.backlogCount, color: 'var(--status-gray)' },
  ]
}
