import { describe, expect, it } from 'vitest'
import type { EffectiveWorkflowResponse, WorkflowStatusResponse } from '@/api/types'
import {
  buildStatusDictionary,
  extractNotionPageId,
  formatTemplateScopeLabel,
  formatWorkflowSourceLabel,
  isNotionResourceUrl,
} from './notionUtils'

describe('Wave 3 scoped workflows and Notion adapter helpers', () => {
  it('strictly detects https Notion URLs and rejects non-Notion or non-HTTPS URLs', () => {
    expect(isNotionResourceUrl('https://www.notion.so/Paper-123456781234123412341234567890ab')).toBe(true)
    expect(isNotionResourceUrl('https://notion.so/123456781234123412341234567890ab')).toBe(true)
    expect(isNotionResourceUrl('https://my-lab.notion.site/Notes-123456781234123412341234567890ab')).toBe(true)

    expect(isNotionResourceUrl('http://www.notion.so/Paper-123456781234123412341234567890ab')).toBe(false)
    expect(isNotionResourceUrl('https://evil.example.com/notion.so/page')).toBe(false)
    expect(isNotionResourceUrl('https://notnotion.site/page')).toBe(false)
    expect(isNotionResourceUrl('javascript:alert(1)')).toBe(false)
    expect(isNotionResourceUrl('')).toBe(false)
    expect(isNotionResourceUrl(null)).toBe(false)
  })

  it('formats workflow source labels for default, inherited, and direct override scopes', () => {
    const base: EffectiveWorkflowResponse = {
      nodeId: 'node-leaf',
      hasDirectOverride: false,
      effectiveScopeNodeId: null,
      effectiveScopeNodeName: null,
      statuses: [],
    }
    expect(formatWorkflowSourceLabel(null)).toBe('默认工作流')
    expect(formatWorkflowSourceLabel(base)).toBe('默认工作流')
    expect(
      formatWorkflowSourceLabel({
        ...base,
        effectiveScopeNodeId: 'node-root',
        effectiveScopeNodeName: 'AI Systems',
      }),
    ).toBe('继承自 AI Systems')
    expect(
      formatWorkflowSourceLabel({
        ...base,
        hasDirectOverride: true,
        effectiveScopeNodeId: 'node-leaf',
        effectiveScopeNodeName: 'KV Cache',
      }),
    ).toBe('独立工作流')
  })

  it('builds a flat status dictionary across default and node-scoped statuses', () => {
    const statuses: WorkflowStatusResponse[] = [
      { id: 's-default', scopeNodeId: null, name: 'In Progress', color: '#3b82f6', category: 'in_progress', sort: 2, isDefault: false },
      { id: 's-scoped', scopeNodeId: 'node-1', name: '精读中', color: '#1d4ed8', category: 'in_progress', sort: 2, isDefault: false },
    ]
    const dict = buildStatusDictionary(statuses)
    expect(dict.get('s-default')?.name).toBe('In Progress')
    expect(dict.get('s-scoped')?.name).toBe('精读中')
    expect(dict.get('s-scoped')?.scopeNodeId).toBe('node-1')
  })

  it('labels task template scopes for current node, ancestor inheritance, and global templates', () => {
    expect(formatTemplateScopeLabel('node-leaf', 'node-leaf')).toBe('本板块')
    expect(formatTemplateScopeLabel('node-root', 'node-leaf')).toBe('继承')
    expect(formatTemplateScopeLabel(null, 'node-leaf')).toBe('全局')
  })

  it('extracts canonical dashed Notion page IDs from URLs, 32-hex IDs, and UUIDs', () => {
    expect(
      extractNotionPageId('https://www.notion.so/Study-Notes-123456781234123412341234567890ab?pvs=4'),
    ).toBe('12345678-1234-1234-1234-1234567890ab')
    expect(extractNotionPageId('123456781234123412341234567890AB')).toBe('12345678-1234-1234-1234-1234567890ab')
    expect(extractNotionPageId('12345678-1234-1234-1234-1234567890ab')).toBe('12345678-1234-1234-1234-1234567890ab')
    expect(extractNotionPageId('   ')).toBe('')
  })
})
