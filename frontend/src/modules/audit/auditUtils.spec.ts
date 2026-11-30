import { describe, expect, it } from 'vitest'
import type { ActivityLogResponse, TrashedNodeItem, TrashedTaskItem } from '@/api/types'
import {
  formatActivityAction,
  getNodeRestorePlan,
  getTaskRestorePlan,
  groupActivitiesByDate,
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
