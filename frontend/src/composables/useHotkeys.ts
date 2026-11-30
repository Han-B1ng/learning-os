import { inject, onMounted, onUnmounted, provide, type InjectionKey } from 'vue'

export type InboxShortcut = 'snooze' | 'organize' | 'priority'
type Shortcut = InboxShortcut | 'sidebar' | 'capture' | 'commands'
type InboxHandler = (action: InboxShortcut) => boolean

const inboxRegistration: InjectionKey<(handler: InboxHandler) => () => void> = Symbol('inbox shortcuts')

export function resolveHotkey(
  event: Pick<KeyboardEvent, 'key' | 'ctrlKey' | 'metaKey' | 'altKey' | 'shiftKey' | 'repeat' | 'isComposing' | 'defaultPrevented'>,
  { editing, modal }: { editing: boolean; modal: boolean },
): Shortcut | undefined {
  if (event.defaultPrevented || event.repeat || event.isComposing || event.altKey || modal) return
  const key = event.key.toLowerCase()
  if (event.metaKey || event.ctrlKey) {
    if (key === 'k' && !event.shiftKey) return 'commands'
    return
  }
  if (editing || event.shiftKey) return
  switch (key) {
    case '[': return 'sidebar'
    case 'c': return 'capture'
    case 'h': return 'snooze'
    case 'm': return 'organize'
    case 'p': return 'priority'
  }
}

export function useHotkeys(actions: Record<'sidebar' | 'capture' | 'commands', () => boolean | void>) {
  let inboxHandler: InboxHandler | undefined
  provide(inboxRegistration, (handler) => {
    inboxHandler = handler
    return () => {
      if (inboxHandler === handler) inboxHandler = undefined
    }
  })

  function onKeydown(event: KeyboardEvent) {
    const active = document.activeElement
    const command = resolveHotkey(event, {
      editing: Boolean(active?.closest('input, textarea, select, [contenteditable]')),
      modal: Boolean(document.querySelector('dialog[open], [aria-modal="true"]')),
    })
    if (!command) return
    const handled = command === 'sidebar' || command === 'capture' || command === 'commands'
      ? actions[command]() !== false
      : inboxHandler?.(command)
    if (handled) event.preventDefault()
  }

  onMounted(() => window.addEventListener('keydown', onKeydown))
  onUnmounted(() => window.removeEventListener('keydown', onKeydown))
}

export function useInboxHotkeys(handler: InboxHandler) {
  const unregister = inject(inboxRegistration)?.(handler)
  if (unregister) onUnmounted(unregister)
}
