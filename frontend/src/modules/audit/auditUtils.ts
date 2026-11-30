import type {
  ActivityLogResponse,
  TrashedNodeItem,
  TrashedTaskItem,
} from '@/api/types'

export type ActivityDateBucketKey = 'today' | 'yesterday' | 'earlier'

export interface ActivityGroup {
  key: ActivityDateBucketKey
  label: string
  items: ActivityLogResponse[]
}

export interface TrashRestorePlan {
  mode: 'direct' | 'reparent'
  statusLabel: string
  needsReparent: boolean
  canMoveToRoot: boolean
}

export function isAiActivity(item: Pick<ActivityLogResponse, 'source' | 'actorType' | 'aiConnectionId'>): boolean {
  const source = (item.source ?? '').toLowerCase()
  const actor = (item.actorType ?? '').toLowerCase()
  return Boolean(item.aiConnectionId) || source.includes('mcp') || source.includes('ai') || actor === 'ai'
}

export function groupActivitiesByDate(
  items: ActivityLogResponse[],
  now: Date = new Date(),
): ActivityGroup[] {
  const todayStart = new Date(now.getFullYear(), now.getMonth(), now.getDate()).getTime()
  const yesterdayStart = todayStart - 86_400_000

  const buckets: Record<ActivityDateBucketKey, ActivityLogResponse[]> = {
    today: [],
    yesterday: [],
    earlier: [],
  }

  for (const item of items) {
    const ts = Date.parse(item.createdAt)
    if (ts >= todayStart) {
      buckets.today.push(item)
    } else if (ts >= yesterdayStart) {
      buckets.yesterday.push(item)
    } else {
      buckets.earlier.push(item)
    }
  }

  const order: { key: ActivityDateBucketKey; label: string }[] = [
    { key: 'today', label: '今天' },
    { key: 'yesterday', label: '昨天' },
    { key: 'earlier', label: '更早' },
  ]

  return order
    .map(({ key, label }) => ({ key, label, items: buckets[key] }))
    .filter((g) => g.items.length > 0)
}

const ACTION_LABELS: Record<string, string> = {
  'workspace.created': '创建学习空间',
  'workspace.updated': '更新学习空间',
  'task.created': '新建任务',
  'task.created_from_template': '从模板新建任务',
  'task.captured_to_inbox': '捕获到收件箱',
  'task.updated': '更新任务',
  'task.organized': '整理归属板块',
  'task.archived': '归档任务',
  'task.unarchived': '取消归档',
  'task.trashed': '移入回收站',
  'task.restored': '恢复任务',
  'task.deleted': '永久删除任务',
  'task_dependency.created': '添加先修依赖',
  'task_dependency.deleted': '移除先修依赖',
  'task_knowledge_link.created': '关联任务板块',
  'task_knowledge_link.deleted': '移除任务关联板块',
  'knowledge_node.created': '新建知识板块',
  'knowledge_node.updated': '更新知识板块',
  'knowledge_node.moved': '移动知识板块',
  'knowledge_node.trashed': '移入回收站',
  'knowledge_node.restored': '恢复知识子树',
  'knowledge_node.deleted': '永久删除板块',
  'node.created': '新建知识板块',
  'node.updated': '更新板块信息',
  'node.moved': '移动板块位置',
  'node.trashed': '移入回收站',
  'node.restored': '恢复知识子树',
  'node.deleted': '永久删除板块',
  'knowledge_link.created': '关联知识板块',
  'knowledge_link.deleted': '移除板块关联',
  'link.created': '关联知识板块',
  'link.deleted': '移除板块关联',
  'external_resource.created': '添加学习资料',
  'external_resource.deleted': '删除学习资料',
  'resource.created': '添加学习资料',
  'resource.deleted': '删除学习资料',
  'saved_view.created': '保存自定义视图',
  'saved_view.updated': '更新视图配置',
  'saved_view.deleted': '删除自定义视图',
  'view.created': '保存自定义视图',
  'view.updated': '更新视图配置',
  'view.deleted': '删除自定义视图',
  'task_template.created': '创建任务模板',
  'task_template.deleted': '删除任务模板',
  'ai_connection.created': '创建 AI 连接',
  'ai_connection.revoked': '撤销访问授权',
}

export function formatActivityAction(item: ActivityLogResponse): {
  verb: string
  target: string
  actorLabel: string
  sourceLabel: string
} {
  const summary = item.summary ?? {}
  const verb = ACTION_LABELS[item.action] ?? item.action
  const identifier = typeof summary.identifier === 'string' ? summary.identifier : ''
  const title =
    typeof summary.title === 'string'
      ? summary.title
      : typeof summary.name === 'string'
        ? summary.name
        : typeof summary.nodeName === 'string'
          ? summary.nodeName
          : item.entityType
  const target = identifier ? `${identifier} · ${title}` : title
  const ai = isAiActivity(item)
  const actorLabel =
    typeof summary.actorName === 'string'
      ? summary.actorName
      : typeof summary.connectionName === 'string'
        ? summary.connectionName
        : ai
          ? 'AI 助手'
          : '当前用户'

  return {
    verb,
    target,
    actorLabel,
    sourceLabel: ai ? 'AI (MCP)' : '用户',
  }
}

export function formatActivityTime(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return '—'
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  return `${hh}:${mm}`
}

export function getNodeRestorePlan(item: Pick<TrashedNodeItem, 'parentId' | 'parentActive'>): TrashRestorePlan {
  if (!item.parentId || item.parentActive) {
    return {
      mode: 'direct',
      statusLabel: '可恢复到原位置',
      needsReparent: false,
      canMoveToRoot: true,
    }
  }
  return {
    mode: 'reparent',
    statusLabel: '原父板块也在回收站',
    needsReparent: true,
    canMoveToRoot: true,
  }
}

export function getTaskRestorePlan(
  item: Pick<TrashedTaskItem, 'primaryNodeId' | 'primaryNodeActive'>,
): TrashRestorePlan {
  if (!item.primaryNodeId || item.primaryNodeActive) {
    return {
      mode: 'direct',
      statusLabel: item.primaryNodeId ? '可恢复到原板块' : '可恢复到收件箱',
      needsReparent: false,
      canMoveToRoot: false,
    }
  }
  return {
    mode: 'reparent',
    statusLabel: '原父板块也在回收站',
    needsReparent: true,
    canMoveToRoot: false,
  }
}
