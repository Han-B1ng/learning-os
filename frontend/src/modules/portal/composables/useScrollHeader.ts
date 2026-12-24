import { onBeforeUnmount, onMounted, ref } from 'vue'

export function useScrollHeader(sectionSelector = '.portal-chapter .section-bar, .portal-arch-frame') {
  const scrolled = ref(false)
  const inSections = ref(false)
  const progress = ref(0)
  let frame = 0
  let observer: ResizeObserver | undefined

  function update() {
    frame = 0
    if (typeof window === 'undefined') return
    scrolled.value = window.scrollY > 24
    const compactHeight = window.innerWidth <= 760 ? 68 : window.innerHeight <= 720 ? 64 : 76
    const bar = document.querySelector(sectionSelector)
    inSections.value =
      scrolled.value &&
      Boolean(bar) &&
      (bar?.getBoundingClientRect().top ?? Number.POSITIVE_INFINITY) <= compactHeight
    const range = document.documentElement.scrollHeight - window.innerHeight
    progress.value = range > 0 ? Math.min(1, Math.max(0, window.scrollY / range)) : 0
  }

  function schedule() {
    if (typeof window === 'undefined') return
    if (!frame) frame = window.requestAnimationFrame(update)
  }

  onMounted(() => {
    update()
    window.addEventListener('scroll', schedule, { passive: true })
    window.addEventListener('resize', schedule)
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(schedule)
      observer.observe(document.body)
    }
  })

  onBeforeUnmount(() => {
    if (typeof window !== 'undefined') {
      window.cancelAnimationFrame(frame)
      window.removeEventListener('scroll', schedule)
      window.removeEventListener('resize', schedule)
    }
    observer?.disconnect()
  })

  return { scrolled, inSections, progress, schedule }
}
