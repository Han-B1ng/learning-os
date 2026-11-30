import { describe, expect, it } from 'vitest'
import { resolveHotkey } from './useHotkeys'

const idle = { editing: false, modal: false }

function event(key: string, overrides: Partial<KeyboardEvent> = {}) {
  return {
    key, altKey: false, ctrlKey: false, metaKey: false, shiftKey: false,
    defaultPrevented: false, repeat: false, isComposing: false, ...overrides,
  }
}

describe('workbench hotkeys', () => {
  it.each([
    ['[', 'sidebar'], ['c', 'capture'], ['s', 'status'], ['h', 'snooze'], ['m', 'organize'], ['p', 'priority'],
  ])('resolves %s only when single-key commands are available', (key, expected) => {
    expect(resolveHotkey(event(key), idle)).toBe(expected)
    expect(resolveHotkey(event(key), { ...idle, editing: true })).toBeUndefined()
    expect(resolveHotkey(event(key), { ...idle, modal: true })).toBeUndefined()
  })

  it.each([{ metaKey: true }, { ctrlKey: true }])('opens commands from an editor with %o', (modifier) => {
    expect(resolveHotkey(event('k', modifier), { ...idle, editing: true })).toBe('commands')
    expect(resolveHotkey(event('k', modifier), { ...idle, modal: true })).toBeUndefined()
    expect(resolveHotkey(event('c', modifier), idle)).toBeUndefined()
  })

  it.each([{ repeat: true }, { isComposing: true }, { altKey: true }, { shiftKey: true }, { defaultPrevented: true }])(
    'leaves the event alone with %o',
    (modifier) => expect(resolveHotkey(event('c', modifier), idle)).toBeUndefined(),
  )
})
