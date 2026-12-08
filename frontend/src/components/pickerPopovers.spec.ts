// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App, type Component } from 'vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import NodePickerPopover from './NodePickerPopover.vue'
import QuickResourcePopover from './QuickResourcePopover.vue'
import { inputValue, pressKey, usePopoverTestAdapter } from './popoverTestUtils'

let app: App | undefined
usePopoverTestAdapter()
afterEach(() => {
  app?.unmount()
  document.body.replaceChildren()
})

function mount(component: Component, props: Record<string, unknown>) {
  const container = document.createElement('div')
  document.body.append(container)
  app = createApp(component, props)
  app.mount(container)
  const trigger = container.querySelector<HTMLButtonElement>('button')!
  trigger.click()
  return { container, trigger }
}

function row(id: string, name: string, pathLabel: string): FlatTreeOption {
  return { id, name, pathLabel, depth: 1, node: { id, name, icon: null, parentId: 'root', workspaceId: 'space',
    isFavorite: false, pinnedX: null, pinnedY: null, archivedAt: null, description: null, sort: 0, version: 1,
    createdAt: '', updatedAt: '', children: [] } }
}

const nodes = [
  row('sql', 'Indexes', 'Database / Indexes'),
  row('locks', 'Locks', 'Database / Locks'),
  row('ui', 'Components', 'Frontend / Components'),
]

describe('NodePickerPopover', () => {
  it('focuses search, filters names and paths, and selects in one Enter', async () => {
    const select = vi.fn()
    const { container, trigger } = mount(NodePickerPopover, { nodes, label: '关联板块', onSelect: select })
    const search = container.querySelector<HTMLInputElement>('input[type="search"]')!
    expect(document.activeElement).toBe(search)
    inputValue(search, 'DATABASE')
    await nextTick()
    const result = () => Array.from(container.querySelectorAll('[role="option"]'))
    expect(result()).toHaveLength(2)
    expect(result()[0]?.textContent).toContain('Database')
    pressKey(search, 'ArrowDown')
    await nextTick()
    expect(result()[1]?.getAttribute('aria-selected')).toBe('true')
    pressKey(search, 'ArrowUp')
    pressKey(search, 'Enter')
    await nextTick()
    expect(select).toHaveBeenCalledExactlyOnceWith('sql')
    expect(trigger.getAttribute('aria-expanded')).toBe('false')
    expect(document.activeElement).toBe(trigger)
    trigger.click()
    await nextTick()
    inputValue(search, 'lOcKs')
    await nextTick()
    expect(result()).toHaveLength(1)
  })

  it('closes on Esc without selecting and lets the optional root be clicked', async () => {
    const select = vi.fn()
    const { container, trigger } = mount(NodePickerPopover, { nodes, label: '父板块', rootLabel: '设为空间顶层', onSelect: select })
    const input = container.querySelector('input')!
    pressKey(input, 'Escape')
    await nextTick()
    expect(trigger.getAttribute('aria-expanded')).toBe('false')
    expect(select).not.toHaveBeenCalled()
    expect(trigger.getAttribute('popovertarget')).toBe(container.querySelector('[popover]')?.id)
    trigger.click()
    container.querySelector<HTMLElement>('[role="option"]')!.click()
    expect(select).toHaveBeenCalledExactlyOnceWith(null)
  })
})

describe('QuickResourcePopover', () => {
  it('focuses the URL, fills a useful title on paste, and saves from that field', async () => {
    const save = vi.fn().mockResolvedValue(undefined)
    const { container, trigger } = mount(QuickResourcePopover, { save })
    const [url, title] = container.querySelectorAll('input')
    expect(document.activeElement).toBe(url)
    inputValue(url, 'https://github.com/vuejs/core', 'insertFromPaste')
    await nextTick()
    expect(title.value).toBe('vuejs/core · GitHub')
    pressKey(url, 'Enter')
    await vi.waitFor(() => expect(trigger.getAttribute('aria-expanded')).toBe('false'))
    expect(save).toHaveBeenCalledExactlyOnceWith({
      title: 'vuejs/core · GitHub', url: 'https://github.com/vuejs/core', resourceType: 'link',
    })
    expect(document.activeElement).toBe(trigger)
  })

  it('infers notes and preserves edits and the open form after a failed save', async () => {
    const save = vi.fn().mockRejectedValue(new Error('保存失败，稍后重试'))
    const { container, trigger } = mount(QuickResourcePopover, { save })
    const [url, title] = container.querySelectorAll('input')
    inputValue(url, 'https://team.notion.site/Study-note', 'insertFromPaste')
    await nextTick()
    expect(container.querySelector('[aria-pressed="true"]')?.textContent).toBe('笔记')
    inputValue(title, '我的笔记')
    inputValue(url, 'https://example.com/research')
    await nextTick()
    pressKey(title, 'Enter')
    await vi.waitFor(() => expect(container.querySelector('[role="alert"]')?.textContent).toContain('保存失败'))
    expect(title.value).toBe('我的笔记')
    expect(trigger.getAttribute('aria-expanded')).toBe('true')
  })
})
