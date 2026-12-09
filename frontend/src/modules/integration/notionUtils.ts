import type { EffectiveWorkflowResponse, UUID, WorkflowStatusCategory, WorkflowStatusResponse } from '@/api/types'

export const WORKFLOW_CATEGORY_LABELS: Record<WorkflowStatusCategory, string> = {
  backlog: '待整理 (Backlog)',
  todo: '待办 (Todo)',
  in_progress: '进行中 (In Progress)',
  review: '复核 (Review)',
  done: '已完成 (Done)',
  canceled: '已取消 (Canceled)',
}

export function isNotionResourceUrl(rawUrl: string | null | undefined): boolean {
  if (!rawUrl) return false
  try {
    const parsed = new URL(rawUrl.trim())
    if (parsed.protocol !== 'https:') return false
    const host = parsed.hostname.toLowerCase()
    return host === 'notion.so' || host.endsWith('.notion.so') || host.endsWith('.notion.site')
  } catch {
    return false
  }
}

export function formatWorkflowSourceLabel(effective: EffectiveWorkflowResponse | null | undefined): string {
  if (!effective) return '默认工作流'
  if (effective.hasDirectOverride) return '独立工作流'
  if (effective.effectiveScopeNodeId && effective.effectiveScopeNodeName) {
    return `继承自 ${effective.effectiveScopeNodeName}`
  }
  return '默认工作流'
}

export function buildStatusDictionary(
  statuses: WorkflowStatusResponse[] | null | undefined,
): Map<UUID, WorkflowStatusResponse> {
  const map = new Map<UUID, WorkflowStatusResponse>()
  for (const status of statuses ?? []) {
    map.set(status.id, status)
  }
  return map
}

export function formatTemplateScopeLabel(
  templateNodeId: UUID | null | undefined,
  currentNodeId: UUID | null | undefined,
): '本板块' | '继承' | '全局' {
  if (!templateNodeId) return '全局'
  if (currentNodeId && templateNodeId === currentNodeId) return '本板块'
  return '继承'
}
