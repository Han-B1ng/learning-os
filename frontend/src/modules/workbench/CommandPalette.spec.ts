// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, h, nextTick, ref } from 'vue'
import { searchKnowledge } from '@/api/graph'
import type { KnowledgeSearchHit } from '@/api/types'
import CommandPalette from './CommandPalette.vue'

vi.mock('@/api/graph', () => ({ searchKnowledge: vi.fn() }))
vi.mock('@/components/BaseModal.vue', () => ({
  default: {
    props: ['open'],
    template: '<div v-if="open"><slot /></div>',
  },
}))

const hit: KnowledgeSearchHit = {
  type: 'resource', id: 'resource-1', nodeId: 'node-1', taskId: 'task-1', label: '索引资料',
  identifier: 'LOS-1', nodePath: '数据库 / 索引', snippet: '练习 B+ 和 锁',
  url: 'https://example.org/index',
}
const search = vi.mocked(searchKnowledge)
let app: ReturnType<typeof createApp>

function mount() {
  const open = ref(true)
  const workspaceId = ref('ws-1')
  const command = vi.fn()
  const selectHit = vi.fn()
  const root = document.createElement('div')
  document.body.append(root)
  app = createApp({
    render: () => h(CommandPalette, {
      open: open.value, workspaceId: workspaceId.value,
      commands: [{ id: 'local', label: 'B+ 本地视图', run: command }],
      onClose: () => { open.value = false },
      onSelectHit: selectHit,
    }),
  })
  app.mount(root)
  const input = root.querySelector('input')!
  return { open, workspaceId, root, input, command, selectHit }
}

async function type(input: HTMLInputElement, value: string) {
  input.value = value
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
}

describe('CommandPalette workspace search', () => {
  beforeEach(() => {
    vi.useFakeTimers()
    search.mockReset()
  })

  afterEach(() => {
    app.unmount()
    document.body.replaceChildren()
    vi.useRealTimers()
  })

  it('starts with local commands and moves from a local match to a highlighted knowledge result', async () => {
    search.mockResolvedValue([hit])
    const { root, input, command, selectHit } = mount()
    expect(root.textContent).toContain('B+ 本地视图')
    expect(search).not.toHaveBeenCalled()
    await type(input, ' B+ ')
    await vi.advanceTimersByTimeAsync(149)
    expect(search).not.toHaveBeenCalled()
    await vi.advanceTimersByTimeAsync(1)
    expect(search).toHaveBeenCalledWith('ws-1', 'B+', expect.any(AbortSignal))
    expect(root.querySelector('mark')?.textContent).toBe('B+')
    expect(root.textContent).toContain('LOS-1')
    expect(root.textContent).toContain('数据库 / 索引')
    expect(root.querySelector<HTMLAnchorElement>('a[target="_blank"]')?.href).toBe(hit.url)

    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown' }))
    root.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    expect(command).not.toHaveBeenCalled()
    expect(selectHit).toHaveBeenCalledWith(hit)
  })

  it('searches one character, aborts on workspace changes and close, and discards stale results', async () => {
    let finishFirst!: (results: KnowledgeSearchHit[]) => void
    search.mockImplementationOnce(() => new Promise(resolve => { finishFirst = resolve }))
    search.mockResolvedValueOnce([{ ...hit, url: 'javascript:alert(1)' }])
    const { root, input, workspaceId, open } = mount()
    await type(input, '锁')
    await vi.advanceTimersByTimeAsync(150)
    expect(search).toHaveBeenNthCalledWith(1, 'ws-1', '锁', expect.any(AbortSignal))
    const firstSignal = search.mock.calls[0][2]
    workspaceId.value = 'ws-2'
    await nextTick()
    expect(firstSignal.aborted).toBe(true)
    await vi.advanceTimersByTimeAsync(150)
    const secondSignal = search.mock.calls[1][2]
    finishFirst([{ ...hit, label: '旧结果' }])
    await Promise.resolve()
    await nextTick()
    expect(root.textContent).not.toContain('旧结果')
    expect(root.querySelector('mark')?.textContent).toBe('锁')
    expect(root.querySelector('a')).toBeNull()

    open.value = false
    await nextTick()
    expect(secondSignal.aborted).toBe(true)
  })
})
