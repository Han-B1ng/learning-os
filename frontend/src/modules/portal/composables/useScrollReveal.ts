import { onBeforeUnmount, onMounted, type Ref } from 'vue'

/**
 * Lightweight zero-jank scroll reveal using IntersectionObserver.
 * Applies `.is-revealed` to `[data-reveal]` elements within the container.
 * Strictly bypassed under `prefers-reduced-motion: reduce` or environments
 * without IntersectionObserver (e.g., SSR / jsdom).
 */
export function useScrollReveal(containerRef: Ref<HTMLElement | undefined>) {
  let observer: IntersectionObserver | undefined

  onMounted(() => {
    const root = containerRef.value
    if (!root) return

    const targets = Array.from(root.querySelectorAll<HTMLElement>('[data-reveal]'))
    if (targets.length === 0) return

    const reducedMotion =
      typeof window !== 'undefined' &&
      typeof window.matchMedia === 'function' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches

    if (reducedMotion || typeof IntersectionObserver === 'undefined') {
      for (const el of targets) {
        el.classList.add('is-revealed')
      }
      return
    }

    observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (!entry.isIntersecting) continue
          entry.target.classList.add('is-revealed')
          observer?.unobserve(entry.target)
        }
      },
      {
        rootMargin: '0px 0px -48px 0px',
        threshold: 0.06,
      },
    )

    for (const el of targets) {
      const rect = el.getBoundingClientRect()
      if (rect.top < (window.innerHeight || 900) * 0.92) {
        el.classList.add('is-revealed')
      } else {
        observer.observe(el)
      }
    }
  })

  onBeforeUnmount(() => {
    observer?.disconnect()
    observer = undefined
  })
}
