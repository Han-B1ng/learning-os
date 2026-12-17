import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { UUID } from '@/api/types'

export const accentColors = [
  { value: 'titanium', label: '钛金', swatch: '#d4d6dd' },
  { value: 'amber', label: '琥珀', swatch: '#9b6719' },
  { value: 'emerald', label: '翡翠', swatch: '#1d8260' },
  { value: 'sky', label: '天蓝', swatch: '#2877a8' },
  { value: 'rose', label: '玫瑰', swatch: '#b04667' },
  { value: 'indigo', label: '靛蓝', swatch: '#5e6ad2' },
  { value: 'graphite', label: '石墨', swatch: '#5b5e68' },
] as const
export type AccentColor = (typeof accentColors)[number]['value']
export type DefaultHome = '/' | '/dashboard' | '/my-tasks'

export type ThemePreference = 'system' | 'light' | 'dark'

export interface ToastItem {
  id: number
  kind: 'info' | 'success' | 'error'
  message: string
}

const STORAGE_KEYS = {
  workspaceId: 'learning-os-active-workspace-id',
  sidebarCollapsed: 'learning-os-sidebar-collapsed',
  sidebarWidth: 'learning-os-sidebar-width',
  inspector: 'learning-os-node-inspector-open',
  accent: 'learning-os-accent-color',
  defaultHome: 'learning-os-default-home',
  colorScheme: 'learning-os-color-scheme',
} as const

function safeStorageGet(key: string): string | null {
  try {
    return window.localStorage.getItem(key)
  } catch {
    return null
  }
}

function safeStorageSet(key: string, value: string | null) {
  try {
    if (value === null) {
      window.localStorage.removeItem(key)
    } else {
      window.localStorage.setItem(key, value)
    }
  } catch {
    // Ignore storage quota or privacy-mode errors; in-memory state still works.
  }
}

function syncMetaColorScheme(preference: ThemePreference) {
  if (typeof document === 'undefined') return
  const meta = document.querySelector<HTMLMetaElement>('meta[name="color-scheme"]')
  if (!meta) return
  meta.content = preference === 'system' ? 'light dark' : preference
}

function readAccent(value: string | null): AccentColor {
  return accentColors.find((item) => item.value === value)?.value ?? 'titanium'
}

export function readDefaultHome(): DefaultHome {
  const value = safeStorageGet(STORAGE_KEYS.defaultHome)
  return value === '/dashboard' || value === '/my-tasks' ? value : '/'
}

function syncAccent(value: AccentColor) {
  if (typeof document !== 'undefined') document.documentElement.dataset.accent = value
}

export function clampSidebar(width: number) {
  return Math.round(Math.max(210, Math.min(340, width)))
}

export const useWorkbenchStore = defineStore('workbench', () => {
  const activeWorkspaceId = ref<UUID | null>(
    typeof window !== 'undefined' ? safeStorageGet(STORAGE_KEYS.workspaceId) : null,
  )

  const sidebarCollapsed = ref<boolean>(
    typeof window !== 'undefined'
      ? safeStorageGet(STORAGE_KEYS.sidebarCollapsed) === 'true'
      : false,
  )

  const sidebarDefaultOpen = ref(!sidebarCollapsed.value)
  const sidebarWidth = ref(clampSidebar(Number(safeStorageGet(STORAGE_KEYS.sidebarWidth)) || 240))
  const accentColor = ref(readAccent(safeStorageGet(STORAGE_KEYS.accent)))
  const defaultHome = ref(readDefaultHome())
  const inspectorOpen = ref(safeStorageGet(STORAGE_KEYS.inspector) !== 'false')

  function setSidebarWidth(width: number) {
    sidebarWidth.value = clampSidebar(width)
    safeStorageSet(STORAGE_KEYS.sidebarWidth, String(sidebarWidth.value))
  }

  function setInspectorOpen(open: boolean) {
    inspectorOpen.value = open
    safeStorageSet(STORAGE_KEYS.inspector, String(inspectorOpen.value))
  }

  function toggleInspector() { setInspectorOpen(!inspectorOpen.value) }

  function setAccentColor(value: AccentColor) {
    accentColor.value = value
    syncAccent(value)
    safeStorageSet(STORAGE_KEYS.accent, value)
  }

  function setDefaultHome(value: DefaultHome) {
    defaultHome.value = value
    safeStorageSet(STORAGE_KEYS.defaultHome, value)
  }

  const initialTheme = (): ThemePreference => {
    if (typeof window === 'undefined') return 'system'
    const stored = safeStorageGet(STORAGE_KEYS.colorScheme)
    return stored === 'light' || stored === 'dark' ? stored : 'system'
  }

  const theme = ref<ThemePreference>(initialTheme())
  const systemPrefersDark = ref<boolean>(
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia('(prefers-color-scheme: dark)').matches
      : false,
  )

  const resolvedTheme = computed<'light' | 'dark'>(() => {
    if (theme.value === 'system') {
      return systemPrefersDark.value ? 'dark' : 'light'
    }
    return theme.value
  })

  // Client-only UI selection & tree expansion state
  const expandedNodeIds = ref<Record<string, boolean>>({})
  const selectedNodeId = ref<UUID | null>(null)
  const focusedNodeId = ref<UUID | null>(null)

  // Transient client toast messages
  const toasts = ref<ToastItem[]>([])
  let toastSeq = 0

  let themeListenersBound = false

  function initThemeSync() {
    syncMetaColorScheme(theme.value)
    syncAccent(accentColor.value)
    if (typeof window === 'undefined' || themeListenersBound) return
    themeListenersBound = true

    if (typeof window.matchMedia === 'function') {
      const mql = window.matchMedia('(prefers-color-scheme: dark)')
      const onMediaChange = (event: MediaQueryListEvent) => {
        systemPrefersDark.value = event.matches
      }
      mql.addEventListener('change', onMediaChange)
    }

    window.addEventListener('storage', (event: StorageEvent) => {
      if (event.key === STORAGE_KEYS.accent) {
        accentColor.value = readAccent(event.newValue)
        syncAccent(accentColor.value)
      }
      if (event.key === STORAGE_KEYS.defaultHome) defaultHome.value = readDefaultHome()
      if (event.key !== STORAGE_KEYS.colorScheme) return
      const next: ThemePreference =
        event.newValue === 'light' || event.newValue === 'dark' ? event.newValue : 'system'
      theme.value = next
      syncMetaColorScheme(next)
    })
  }

  function setTheme(next: ThemePreference) {
    theme.value = next
    safeStorageSet(STORAGE_KEYS.colorScheme, next === 'system' ? null : next)
    syncMetaColorScheme(next)
  }

  function setActiveWorkspaceId(id: UUID | null) {
    if (activeWorkspaceId.value !== id) {
      activeWorkspaceId.value = id
      selectedNodeId.value = null
      focusedNodeId.value = null
      safeStorageSet(STORAGE_KEYS.workspaceId, id)
    }
  }

  function setSidebarOpen(open: boolean, persist = true) {
    sidebarCollapsed.value = !open
    if (persist) {
      sidebarDefaultOpen.value = open
      safeStorageSet(STORAGE_KEYS.sidebarCollapsed, String(!open))
    }
  }

  function toggleSidebar() { setSidebarOpen(sidebarCollapsed.value) }

  function setNodeExpanded(nodeId: UUID, expanded: boolean) {
    expandedNodeIds.value = {
      ...expandedNodeIds.value,
      [nodeId]: expanded,
    }
  }

  function selectNode(nodeId: UUID | null) {
    selectedNodeId.value = nodeId
  }

  function focusNode(nodeId: UUID | null) {
    focusedNodeId.value = nodeId
  }

  function pushToast(message: string, kind: ToastItem['kind'] = 'info', durationMs = 4000) {
    const id = ++toastSeq
    toasts.value = [...toasts.value, { id, kind, message }]
    if (typeof window !== 'undefined' && durationMs > 0) {
      window.setTimeout(() => dismissToast(id), durationMs)
    }
  }

  function dismissToast(id: number) {
    toasts.value = toasts.value.filter((item) => item.id !== id)
  }

  return {
    activeWorkspaceId,
    sidebarCollapsed, sidebarDefaultOpen, sidebarWidth, inspectorOpen, setSidebarWidth, toggleInspector,
    theme, accentColor, defaultHome, setAccentColor, setDefaultHome, setSidebarOpen, setInspectorOpen,
    systemPrefersDark,
    resolvedTheme,
    expandedNodeIds,
    selectedNodeId,
    focusedNodeId,
    toasts,
    initThemeSync,
    setTheme,
    setActiveWorkspaceId,
    toggleSidebar,
    setNodeExpanded,
    selectNode,
    focusNode,
    pushToast,
    dismissToast,
  }
})
