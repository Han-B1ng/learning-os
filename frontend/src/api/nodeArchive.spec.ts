import { describe, expect, it, vi, beforeEach } from 'vitest'
import { apiClient } from './client'
import { getWorkspaceGraph } from './graph'
import { archiveNode, getKnowledgeTree, unarchiveNode } from './knowledgeTree'

describe('Node archive and includeArchived API client helpers', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
  })

  it('calls archive and unarchive endpoints with optimistic lock version', async () => {
    const postSpy = vi.spyOn(apiClient, 'post').mockResolvedValue({ data: { id: 'node-1', version: 2 } })

    await archiveNode('ws-1', 'node-1', { version: 1 })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/workspaces/ws-1/nodes/node-1/archive', { version: 1 })

    await unarchiveNode('ws-1', 'node-1', { version: 2 })
    expect(postSpy).toHaveBeenCalledWith('/api/v1/workspaces/ws-1/nodes/node-1/unarchive', { version: 2 })
  })

  it('passes includeArchived query parameter when requested for tree and graph', async () => {
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({ data: [] })

    await getKnowledgeTree('ws-1')
    expect(getSpy).toHaveBeenLastCalledWith('/api/v1/workspaces/ws-1/tree', { params: undefined })

    await getKnowledgeTree('ws-1', { includeArchived: true })
    expect(getSpy).toHaveBeenLastCalledWith('/api/v1/workspaces/ws-1/tree', { params: { includeArchived: true } })

    await getWorkspaceGraph('ws-1')
    expect(getSpy).toHaveBeenLastCalledWith('/api/v1/workspaces/ws-1/graph', { params: undefined })

    await getWorkspaceGraph('ws-1', { includeArchived: true })
    expect(getSpy).toHaveBeenLastCalledWith('/api/v1/workspaces/ws-1/graph', { params: { includeArchived: true } })
  })
})
