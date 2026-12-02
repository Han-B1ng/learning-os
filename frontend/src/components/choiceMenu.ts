export function menuIndex(index: number, length: number, key: string): number {
  if (length < 1 || key === 'Home') return 0
  if (key === 'End') return length - 1
  const offset = key === 'ArrowUp' ? -1 : key === 'ArrowDown' ? 1 : 0
  return (index + offset + length) % length
}

export function menuPlacement(
  rect: Pick<DOMRect, 'left' | 'right' | 'top' | 'bottom' | 'width'>,
  viewportWidth: number,
  viewportHeight: number,
  { minWidth = 170, preferredHeight = 160, maxHeight = 260 } = {},
) {
  const gutter = 8
  const offset = 4
  const width = Math.min(Math.max(rect.width, minWidth), viewportWidth - 2 * gutter)
  const below = viewportHeight - rect.bottom - gutter - offset
  const above = rect.top - gutter - offset
  const up = below < preferredHeight && above > below
  return {
    left: Math.max(gutter, Math.min(rect.left, viewportWidth - width - gutter)),
    width, up, top: rect.bottom + offset, bottom: viewportHeight - rect.top + offset,
    maxHeight: Math.max(0, Math.min(maxHeight, up ? above : below)),
  }
}
