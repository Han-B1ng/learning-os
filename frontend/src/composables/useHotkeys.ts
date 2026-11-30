import { inject, onMounted, onUnmounted, provide, type InjectionKey } from 'vue'

export type TaskShortcut = 'status' | 'priority' | 'organize' | 'snooze'
export type InboxShortcut = TaskShortcut
type Shortcut = TaskShortcut | 'sidebar' | 'capture' | 'commands'
type TaskShortcutHandler = (action: TaskShortcut) => boolean

const taskShortcutRegistration: InjectionKey<(handler: TaskShortcutHandler) => () => void> =
  Symbol('task shortcuts')

export function resolveHotkey(
  event: Pick<
    KeyboardEvent,
    'key' | 'ctrlKey' | 'metaKey' | 'altKey' | 'shiftKey' | 'repeat' | 'isComposing' | 'defaultPrevented'
  >,
  { editing, modal }: { editing: boolean; modal: boolean },
): Shortcut | undefined {
  if (event.defaultPrevented || event.repeat || event.isComposing || event.altKey || modal) return
  const key = event.key.toLowerCase()
  if (event.metaKey || event.ctrlKey) {
    if (key === 'k' && !event.shiftKey) return 'commands'
    return
  }
  if (!editing && key === '?') return 'commands'
  if (editing || event.shiftKey) return
  switch (key) {
    case '[':
      return 'sidebar'
    case 'c':
      return 'capture'
    case 's':
      return 'status'
    case 'p':
      return 'priority'
    case 'm':
      return 'organize'
    case 'h':
      return 'snooze'
  }
}

export function hasOpenOverlay(root: Document = document): boolean {
  try {
    return Boolean(root.querySelector('dialog[open], [aria-modal="true"], :popover-open'))
  } catch {
    return Boolean(root.querySelector('dialog[open], [aria-modal="true"]'))
  }
}

export function useHotkeys(actions: Record<'sidebar' | 'capture' | 'commands', () => boolean | void>) {
  let taskHandler: TaskShortcutHandler | undefined
  provide(taskShortcutRegistration, (handler) => {
    taskHandler = handler
    return () => {
      if (taskHandler === handler) taskHandler = undefined
    }
  })

  function onKeydown(event: KeyboardEvent) {
    const active = document.activeElement
    const command = resolveHotkey(event, {
      editing: Boolean(active?.closest('input, textarea, select, [contenteditable]')),
      modal: hasOpenOverlay(document),
    })
    if (!command) return
    const handled =
      command === 'sidebar' || command === 'capture' || command === 'commands'
        ? actions[command]() !== false
        : taskHandler?.(command)
    if (handled) event.preventDefault()
  }

  onMounted(() => window.addEventListener('keydown', onKeydown))
  onUnmounted(() => window.removeEventListener('keydown', onKeydown))
}

export function useTaskHotkeys(handler: TaskShortcutHandler) {
  const unregister = inject(taskShortcutRegistration)?.(handler)
  if (unregister) onUnmounted(unregister)
}

export function useInboxHotkeys(handler: TaskShortcutHandler) {
  useTaskHotkeys(handler)
}
