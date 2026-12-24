import { computed, ref } from 'vue'

export type PortalLocale = 'zh' | 'en'

const STORAGE_KEY = 'learning-os-portal-locale'

function readInitialLocale(): PortalLocale {
  if (typeof window === 'undefined') return 'zh'
  try {
    const stored = window.localStorage?.getItem(STORAGE_KEY)
    return stored === 'en' ? 'en' : 'zh'
  } catch {
    return 'zh'
  }
}

const portalLocale = ref<PortalLocale>(readInitialLocale())

export function usePortalLocale() {
  const isEn = computed(() => portalLocale.value === 'en')

  function setLocale(next: PortalLocale) {
    portalLocale.value = next
    if (typeof window === 'undefined') return
    try {
      window.localStorage?.setItem(STORAGE_KEY, next)
    } catch {
      // Ignore storage failures in restricted or private browsing contexts.
    }
  }

  function toggleLocale() {
    setLocale(portalLocale.value === 'en' ? 'zh' : 'en')
  }

  return {
    portalLocale,
    isEn,
    toggleLocale,
    setLocale,
  }
}
