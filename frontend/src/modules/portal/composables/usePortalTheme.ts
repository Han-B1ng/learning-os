import { computed } from 'vue'
import { useWorkbenchStore } from '@/stores/workbench'

export function usePortalTheme() {
  const workbench = useWorkbenchStore()

  const dark = computed(() => {
    if (workbench.theme === 'dark') return true
    if (workbench.theme === 'light') return false
    return typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: dark)').matches
  })

  const portalTheme = computed<'dark' | 'light'>(() => (dark.value ? 'dark' : 'light'))

  function toggleTheme() {
    workbench.setTheme(dark.value ? 'light' : 'dark')
  }

  return { dark, portalTheme, toggleTheme }
}
