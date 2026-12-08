// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { KnowledgeTreeNodeResponse } from '@/api/types'
import { usePopoverTestAdapter } from '@/components/popoverTestUtils'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import NodeOverviewTab from './NodeOverviewTab.vue'

const mutations = vi.hoisted(() => ({ move: vi.fn(), deleteResource: vi.fn(), deleteLink: vi.fn() }))

vi.mock('@/modules/graph/LocalGraphCanvas.vue', () => ({ default: { render: () => null } }))
vi.mock('@/modules/audit/EntityActivity.vue', () => ({ default: { render: () => null } }))
vi.mock('@/api/queries', async () => {
  const { ref } = await import('vue')
  const query = (value: unknown = undefined) => ({ data: ref(value), isPending: ref(false), isError: ref(false) })
  const mutation = (mutateAsync = vi.fn()) => ({ mutateAsync, isPending: ref(false) })
  return {
    useActivitiesQuery: () => query(),
    useBacklinksQuery: () => query(),
    useLocalGraphQuery: () => query(),
    useTasksQuery: () => query([]),
    useNodeLinksQuery: () => query([{ id: 'edge', sourceNodeId: 'current', targetNodeId: 'peer' }]),
    useResourcesQuery: () => query([{ id: 'resource', title: 'Reference note', url: 'https://example.com/note', resourceType: 'note' }]),
    useCreateLinkMutation: () => mutation(),
    useCreateNodeMutation: () => mutation(),
    useCreateResourceMutation: () => mutation(),
    useDeleteLinkMutation: () => mutation(mutations.deleteLink),
    useDeleteResourceMutation: () => mutation(mutations.deleteResource),
    useMoveNodeMutation: () => mutation(mutations.move),
    useTrashNodeMutation: () => mutation(),
    useUpdateNodeMutation: () => mutation(),
  }
})

function makeNode(id: string, name: string, parentId: string | null, children: KnowledgeTreeNodeResponse[] = []): KnowledgeTreeNodeResponse {
  return { id, name, parentId, children, workspaceId: 'space', icon: null, description: null,
    isFavorite: false, pinnedX: null, pinnedY: null, archivedAt: null, version: 7, sort: 0, createdAt: '', updatedAt: '' }
}
const current = makeNode('current', 'Indexes', 'parent', [makeNode('child', 'Index types', 'current')])
const nodes = flattenKnowledgeTree([
  makeNode('grand', 'Study', null, [makeNode('parent', 'Database', 'grand', [current])]),
  makeNode('peer', 'Query planner', null),
])
let app: App | undefined
usePopoverTestAdapter()
afterEach(() => {
  app?.unmount()
  document.body.replaceChildren()
  vi.clearAllMocks()
})

async function mount(mode: 'document' | 'inspector') {
  const container = document.createElement('main')
  document.body.append(container)
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/node/:nodeId', name: 'node', component: { render: () => null } }],
  })
  await router.push('/node/current')
  app = createApp(NodeOverviewTab, {
    mode, workspaceId: 'space', workspace: null, node: current, graphNode: null,
    graphNodesMap: new Map(), flatNodes: nodes, nodePath: 'Study / Database / Indexes',
  })
  app.use(router).use(createPinia()).mount(container)
  return container
}

describe('NodeOverviewTab metadata', () => {
  it('separates clickable ancestors from horizontal links and keeps one resource list', async () => {
    const view = await mount('document')
    const crumbs = Array.from(view.querySelectorAll('nav[aria-label="板块路径"] a'))
    expect(crumbs.map((link) => [link.textContent, link.getAttribute('href')]))
      .toEqual([['Study', '/node/grand'], ['Database', '/node/parent']])
    const linkRow = Array.from(view.querySelectorAll('.los-document-meta dt')).find((el) => el.textContent === '关联板块')!
    expect(linkRow.nextElementSibling?.querySelector('a')?.getAttribute('href')).toBe('/node/peer')
    expect(linkRow.nextElementSibling?.querySelector('a[href="/node/parent"]')).toBeNull()
    view.querySelector<HTMLButtonElement>('button[aria-label="添加资料"]')!.click()
    await nextTick()
    expect(view.querySelectorAll('a[title="Reference note"]')).toHaveLength(1)
    expect(view.querySelector('.los-document-meta [popover] input[type="url"]')).not.toBeNull()
    view.querySelector<HTMLButtonElement>('button[aria-label="移除资料 Reference note"]')!.click()
    expect(mutations.deleteResource).toHaveBeenCalledOnce()
  })

  it('opens inspector actions in place and moves to root without a second submission', async () => {
    const view = await mount('inspector')
    const parent = view.querySelector<HTMLButtonElement>('button[aria-label="设置父板块"]')!
    parent.click()
    await nextTick()
    const choices = Array.from(view.querySelectorAll<HTMLElement>('[aria-label="设置父板块"][role="listbox"] [role="option"]'))
    expect(choices.some((item) => item.textContent?.includes('Index types'))).toBe(false)
    expect(choices[0]?.textContent).toContain('设为空间顶层')
    choices[0]?.click()
    expect(mutations.move).toHaveBeenCalledExactlyOnceWith({
      workspaceId: 'space', nodeId: 'current', payload: { parentId: null, version: 7 },
    })
    const shortcut = Array.from(view.querySelectorAll<HTMLButtonElement>('.inspector-menu-panel button'))
      .find((button) => button.textContent === '添加资料')!
    shortcut.click()
    await nextTick()
    expect(document.activeElement?.getAttribute('type')).toBe('url')
    view.querySelector<HTMLButtonElement>('button[aria-label="关联板块"]')!.click()
    await nextTick()
    expect(view.querySelector('button[aria-label="添加资料"]')?.getAttribute('aria-expanded')).toBe('false')
  })
})
