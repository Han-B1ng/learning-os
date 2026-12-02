import { afterEach, beforeEach, vi } from 'vitest'

export function usePopoverTestAdapter() {
  let current: HTMLElement | undefined
  function toggle(panel: HTMLElement, open: boolean) {
    panel.dispatchEvent(Object.assign(new Event('beforetoggle'), { newState: open ? 'open' : 'closed' }))
  }

  beforeEach(() => {
    // jsdom lacks the browser top layer. Emulate only the native beforetoggle contract.
    Object.defineProperties(HTMLElement.prototype, {
      showPopover: { configurable: true, value(this: HTMLElement) {
        if (current && current !== this) toggle(current, false)
        current = this
        toggle(this, true)
      } },
      hidePopover: { configurable: true, value(this: HTMLElement) {
        if (current === this) current = undefined
        toggle(this, false)
      } },
      scrollIntoView: { configurable: true, value: vi.fn() },
    })
  })
  afterEach(() => { current = undefined })
}

export function inputValue(input: HTMLInputElement, value: string, inputType = 'insertText') {
  input.value = value
  input.dispatchEvent(new InputEvent('input', { bubbles: true, inputType, data: value }))
}

export function pressKey(element: HTMLElement, key: string) {
  element.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
}
