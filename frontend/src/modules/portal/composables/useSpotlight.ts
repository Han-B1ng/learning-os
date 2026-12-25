interface PendingSpotlight {
  clientX: number
  clientY: number
  rafId: number
}

const pendingMap = new WeakMap<HTMLElement, PendingSpotlight>()

export function moveSpotlight(event: PointerEvent) {
  if (event.pointerType === 'touch') return
  const card = event.currentTarget as HTMLElement | null
  if (!card) return

  const existing = pendingMap.get(card)
  if (existing) {
    existing.clientX = event.clientX
    existing.clientY = event.clientY
    return
  }

  const state: PendingSpotlight = {
    clientX: event.clientX,
    clientY: event.clientY,
    rafId: 0,
  }

  state.rafId = requestAnimationFrame(() => {
    pendingMap.delete(card)
    const bounds = card.getBoundingClientRect()
    card.style.setProperty('--spot-x', `${state.clientX - bounds.left}px`)
    card.style.setProperty('--spot-y', `${state.clientY - bounds.top}px`)
  })

  pendingMap.set(card, state)
}
