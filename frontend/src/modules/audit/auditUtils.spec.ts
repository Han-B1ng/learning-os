import { describe, expect, it } from 'vitest'
import type { ActivityLogResponse, TrashedNodeItem, TrashedTaskItem } from '@/api/types'
import {
  activityBody,
  activityLane,
  annotateActivities,
  coalesceActivities,
  formatActivityAction,
  getNodeRestorePlan,
  getTaskRestorePlan,
  groupActivitiesByDate,
  groupTimelineByDay,
  isAiActivity,
} from './auditUtils'

function makeActivity(overrides: Partial<ActivityLogResponse>): ActivityLogResponse {
  return {
    id: 'act-1',
    workspaceId: 'ws-1',
    actorUserId: 'u-1',
    actorType: 'user',
    aiConnectionId: null,
    source: 'web',
    action: 'task.updated',
    entityType: 'task',
    entityId: 't-1',
    summary: { identifier: 'LOS-016', title: '数据库事务与 ACID' },
    createdAt: '2026-11-30T09:42:00+08:00',
    ...overrides,
  }
}

describe('auditUtils — activity timeline & trash restore plans', () => {
  it('groups activities into 今天, 昨天, and 更早 buckets', () => {
    const now = new Date('2026-11-30T14:00:00+08:00')
    const items: ActivityLogResponse[] = [
      makeActivity({ id: 'a1', createdAt: '2026-11-30T09:42:00+08:00' }),
      makeActivity({ id: 'a2', createdAt: '2026-11-29T17:18:00+08:00' }),
      makeActivity({ id: 'a3', createdAt: '2026-11-25T10:00:00+08:00' }),
    ]

    const groups = groupActivitiesByDate(items, now)
    expect(groups.map((g) => g.label)).toEqual(['今天', '昨天', '更早'])
    expect(groups[0]?.items.map((i) => i.id)).toEqual(['a1'])
    expect(groups[1]?.items.map((i) => i.id)).toEqual(['a2'])
    expect(groups[2]?.items.map((i) => i.id)).toEqual(['a3'])
  })

  it('distinguishes user vs AI (MCP) activity sources and formats action summaries', () => {
    const userAct = makeActivity({ source: 'web', actorType: 'user', aiConnectionId: null })
    const aiAct = makeActivity({
      source: 'mcp',
      actorType: 'ai',
      aiConnectionId: 'conn-1',
      action: 'task.captured_to_inbox',
      summary: { title: '复现并发读取实验', connectionName: '日常学习助手' },
    })

    expect(isAiActivity(userAct)).toBe(false)
    expect(isAiActivity(aiAct)).toBe(true)
    expect(formatActivityAction(userAct).sourceLabel).toBe('用户')
    expect(formatActivityAction(aiAct)).toMatchObject({
      sourceLabel: 'AI (MCP)',
      actorLabel: '日常学习助手',
      verb: '捕获到收件箱',
      target: '复现并发读取实验',
    })
  })

  it('determines direct vs reparent restore plans for trashed nodes and tasks', () => {
    const activeParentNode: TrashedNodeItem = {
      id: 'n1', name: '网络专题备忘', parentId: 'n-root', parentActive: true, deletedAt: '2026-11-30T00:00:00Z', version: 1,
    }
    const trashedParentNode: TrashedNodeItem = {
      id: 'n2', name: '隔离级别实验归档', parentId: 'n-dead', parentActive: false, deletedAt: '2026-11-30T00:00:00Z', version: 1,
    }
    const rootNode: TrashedNodeItem = {
      id: 'n3', name: '顶层板块', parentId: null, parentActive: false, deletedAt: '2026-11-30T00:00:00Z', version: 1,
    }

    expect(getNodeRestorePlan(activeParentNode)).toMatchObject({ mode: 'direct', needsReparent: false })
    expect(getNodeRestorePlan(rootNode)).toMatchObject({ mode: 'direct', needsReparent: false })
    expect(getNodeRestorePlan(trashedParentNode)).toMatchObject({
      mode: 'reparent',
      needsReparent: true,
      canMoveToRoot: true,
      statusLabel: '原父板块也在回收站',
    })

    const activeParentTask: TrashedTaskItem = {
      id: 't1', taskKey: 'LOS-031', title: '阅读文档', primaryNodeId: 'n-sql', primaryNodeName: 'SQL 深入', primaryNodeActive: true, deletedAt: '2026-11-30T00:00:00Z', version: 1,
    }
    const deadParentTask: TrashedTaskItem = {
      id: 't2', taskKey: 'LOS-032', title: '归档任务', primaryNodeId: 'n-dead', primaryNodeName: '旧板块', primaryNodeActive: false, deletedAt: '2026-11-30T00:00:00Z', version: 1,
    }

    expect(getTaskRestorePlan(activeParentTask)).toMatchObject({ mode: 'direct', needsReparent: false })
    expect(getTaskRestorePlan(deadParentTask)).toMatchObject({
      mode: 'reparent',
      needsReparent: true,
      canMoveToRoot: false,
    })
  })
})

describe('activity center timeline', () => {
  const at = (minutes: number) => new Date(2026, 10, 30, 12, minutes).toISOString()
  const task = (id: string, minute: number, statusId: string) =>
    makeActivity({ id, createdAt: at(minute), summary: { statusId } })

  it('folds consecutive metadata edits while preserving known transitions and unknown first statuses', () => {
    const items = annotateActivities([
      task('edit-2', 5, 'doing'), task('edit-1', 4, 'doing'),
      task('started', 3, 'doing'), task('first', 2, 'todo'),
    ])
    expect(coalesceActivities(items).map(({ id, mergedCount }) => [id, mergedCount])).toEqual([
      ['edit-2', 2], ['started', 1], ['first', 1],
    ])
    expect(items.map(activityLane)).toEqual(['organize', 'organize', 'progress', 'organize'])
    expect(coalesceActivities(items, 'edit-1').map((item) => item.id)).toContain('edit-1')
  })

  it('keeps edits apart across actors, MCP connections, the five-minute window and midnight', () => {
    const node = (id: string, createdAt: string, other: Partial<ActivityLogResponse> = {}) =>
      makeActivity({ id, entityType: 'knowledge_node', action: 'knowledge_node.updated', createdAt, ...other })
    const entries = annotateActivities([
      node('web', at(12)), node('ai-one', at(11), { actorType: 'ai', source: 'mcp', aiConnectionId: 'one' }),
      node('ai-two', at(10), { actorType: 'ai', source: 'mcp', aiConnectionId: 'two' }),
      node('latest', at(9)), node('four-ago', at(5)), node('eight-ago', at(1)),
      node('midnight', new Date(2026, 10, 30, 0, 1).toISOString()),
      node('yesterday', new Date(2026, 10, 29, 23, 59).toISOString()),
    ])
    expect(coalesceActivities(entries).map(({ id, mergedCount }) => [id, mergedCount])).toEqual([
      ['web', 1], ['ai-one', 1], ['ai-two', 1], ['latest', 2], ['eight-ago', 1], ['midnight', 1], ['yesterday', 1],
    ])
    expect(groupTimelineByDay(entries, new Date(at(15))).map(({ label, items }) => [label, items.length])).toEqual([
      ['今天', 7], ['昨天', 1],
    ])
  })

  it('routes captured tasks to planning and preserves Markdown comments for either entity', () => {
    const [nodeNote, taskNote, newTask] = annotateActivities([
      makeActivity({ action: 'knowledge_node.commented', entityType: 'knowledge_node', summary: { body: '## 数据库复盘' } }),
      makeActivity({ action: 'task.commented', summary: { body: '**完成实验**' } }),
      makeActivity({ action: 'task.created_from_template' }),
    ])
    expect(activityBody(nodeNote!)).toBe('## 数据库复盘')
    expect(activityBody(taskNote!)).toBe('**完成实验**')
    expect([nodeNote!, taskNote!, newTask!].map(activityLane)).toEqual(['reflection', 'reflection', 'planning'])
  })
})
