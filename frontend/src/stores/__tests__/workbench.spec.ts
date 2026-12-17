// @vitest-environment jsdom
import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { accentColors, useWorkbenchStore } from '../workbench'

describe('useWorkbenchStore accent & theme defaults', () => {
  beforeEach(() => {
    window.localStorage.clear()
    delete document.documentElement.dataset.accent
    setActivePinia(createPinia())
  })

  it('defaults to the family titanium inverted accent and lists it first', () => {
    expect(accentColors[0]?.value).toBe('titanium')
    const store = useWorkbenchStore()
    expect(store.accentColor).toBe('titanium')

    store.initThemeSync()
    expect(document.documentElement.dataset.accent).toBe('titanium')
  })

  it('persists and syncs accent color switches and falls back to titanium on unknown values', () => {
    const store = useWorkbenchStore()
    store.setAccentColor('emerald')
    expect(store.accentColor).toBe('emerald')
    expect(document.documentElement.dataset.accent).toBe('emerald')
    expect(window.localStorage.getItem('learning-os-accent-color')).toBe('emerald')

    store.setAccentColor('titanium')
    expect(document.documentElement.dataset.accent).toBe('titanium')

    window.localStorage.setItem('learning-os-accent-color', 'nonexistent-color')
    setActivePinia(createPinia())
    const freshStore = useWorkbenchStore()
    expect(freshStore.accentColor).toBe('titanium')
  })
})
