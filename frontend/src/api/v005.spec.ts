import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { InternalAxiosRequestConfig } from 'axios'
import { apiClient } from './client'
import { listActivities } from './activities'
import { createConnection, listConnections, revokeConnection } from './aiConnections'
import { listInboxTasks } from './inbox'
import { getBacklinks, getLocalGraph, permanentlyDeleteNode, restoreNode, trashNode, updateKnowledgeNode } from './knowledgeTree'
import { createResource, deleteResource, listResources } from './resources'
import { addDependency, createTaskFromTemplate, listTasks, removeDependency, updateTask } from './tasks'
import { createTemplate, deleteTemplate, listTemplates } from './templates'
import { getWorkspaceTrash } from './trash'
import { createView, deleteView, listViews, updateView } from './views'
import { createWorkspace } from './workspaces'

const base = '/api/v1/workspaces/ws'
const expires = '2026-12-01T01:00:00Z'
const seen: { method?: string; url: string; body?: unknown }[] = []
const previousAdapter = apiClient.defaults.adapter

beforeEach(() => {
  seen.length = 0
  apiClient.defaults.adapter = async (config: InternalAxiosRequestConfig) => {
    seen.push({
      method: config.method,
      url: apiClient.getUri(config),
      body: typeof config.data === 'string' ? JSON.parse(config.data) : config.data,
    })
    return { config, status: 200, statusText: 'OK', headers: {}, data: { fixture: true } }
  }
})
afterEach(() => { apiClient.defaults.adapter = previousAdapter })

describe('V005 REST client', () => {
  it.each([
    [() => listTasks('ws', { nodeId: 'node', includeSubtree: true, statusId: 'status', includeInbox: false, includeSnoozed: true, priority: 'urgent' }),
      '/tasks?nodeId=node&includeSubtree=true&statusId=status&includeInbox=false&includeSnoozed=true&priority=urgent'],
    [() => listInboxTasks('ws', { includeSnoozed: false, priority: 'none' }), '/inbox?includeSnoozed=false&priority=none'],
    [() => listInboxTasks('ws'), '/inbox'],
    [() => getLocalGraph('ws', 'node', { depth: 2 }), '/nodes/node/local-graph?depth=2'],
    [() => getBacklinks('ws', 'node'), '/nodes/node/backlinks'],
    [() => listActivities('ws', { limit: 20, cursor: 'A+/=?' }), '/activities?limit=20&cursor=A%2B%2F%3D%3F'],
    [() => listResources('ws', { taskId: 'task' }), '/resources?taskId=task'],
    [() => getWorkspaceTrash('ws'), '/trash'],
    [() => listTemplates('ws'), '/templates'],
    [() => listViews('ws'), '/views'],
  ])('reads %s using the documented path and query parameters', async (request, path) => {
    expect(await request()).toEqual({ fixture: true })
    expect(seen).toEqual([{ method: 'get', url: base + path }])
  })

  it('serializes versioned node and task changes and template/dependency requests', async () => {
    await updateKnowledgeNode('ws', 'node', { isFavorite: true, pinnedX: 0, pinnedY: -4, version: 2 })
    await trashNode('ws', 'node', { version: 3 })
    await restoreNode('ws', 'node', { moveToRoot: true, version: 4 })
    await permanentlyDeleteNode('ws', 'node')
    await updateTask('ws', 'task', { snoozedUntil: expires, startDate: '2026-11-30', dueDate: '2026-12-02', version: 7 })
    await updateTask('ws', 'task', { clearSnooze: true, version: 8 })
    await createTaskFromTemplate('ws', { templateId: 'tmpl', title: '实验', nodeId: 'node' })
    await addDependency('ws', 'task', { blockerTaskId: 'dependency' })
    await removeDependency('ws', 'task', 'dependency')
    expect(seen).toEqual([
      { method: 'patch', url: base + '/nodes/node', body: { isFavorite: true, pinnedX: 0, pinnedY: -4, version: 2 } },
      { method: 'post', url: base + '/nodes/node/trash', body: { version: 3 } },
      { method: 'post', url: base + '/nodes/node/restore', body: { moveToRoot: true, version: 4 } },
      { method: 'delete', url: base + '/nodes/node' },
      { method: 'patch', url: base + '/tasks/task', body: { snoozedUntil: expires, startDate: '2026-11-30', dueDate: '2026-12-02', version: 7 } },
      { method: 'patch', url: base + '/tasks/task', body: { clearSnooze: true, version: 8 } },
      { method: 'post', url: base + '/tasks/from-template', body: { templateId: 'tmpl', title: '实验', nodeId: 'node' } },
      { method: 'post', url: base + '/tasks/task/dependencies', body: { blockerTaskId: 'dependency' } },
      { method: 'delete', url: base + '/tasks/task/dependencies/dependency' },
    ])
  })

  it('keeps workspace, views, resources, templates and AI connection writes on the correct scopes', async () => {
    const view = { name: '周计划', filterConfig: { priority: ['high'] }, displayConfig: { groupBy: 'node' } }
    const resource = { title: '示例', url: 'https://example.com', nodeId: 'node', resourceType: 'link' } as const
    const template = { name: '精读资料', subtaskTitles: ['提取问题'] }
    const ai = { name: '学习助手', workspaceIds: ['ws'], provider: 'custom', permissions: ['read'], expiresAt: expires }
    await createWorkspace({ name: '学习', issuePrefix: 'LOS' })
    await createView('ws', view)
    await updateView('ws', 'view', { sort: 0 })
    await deleteView('ws', 'view')
    await createResource('ws', resource)
    await deleteResource('ws', 'resource')
    await createTemplate('ws', template)
    await deleteTemplate('ws', 'tmpl')
    await listConnections()
    await createConnection(ai)
    await revokeConnection('connection')
    expect(seen).toEqual([
      { method: 'post', url: '/api/v1/workspaces', body: { name: '学习', issuePrefix: 'LOS' } },
      { method: 'post', url: base + '/views', body: view },
      { method: 'patch', url: base + '/views/view', body: { sort: 0 } },
      { method: 'delete', url: base + '/views/view' },
      { method: 'post', url: base + '/resources', body: resource },
      { method: 'delete', url: base + '/resources/resource' },
      { method: 'post', url: base + '/templates', body: template },
      { method: 'delete', url: base + '/templates/tmpl' },
      { method: 'get', url: '/api/v1/ai-connections' },
      { method: 'post', url: '/api/v1/ai-connections', body: ai },
      { method: 'post', url: '/api/v1/ai-connections/connection/revoke' },
    ])
  })
})
