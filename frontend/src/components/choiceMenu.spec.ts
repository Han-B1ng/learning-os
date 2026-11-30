import { describe, expect, it } from 'vitest'
import { menuIndex, menuPlacement } from './choiceMenu'

describe('choice menu keyboard navigation', () => {
  it('wraps, jumps to the edges and handles an empty list', () => {
    expect(menuIndex(3, 4, 'ArrowDown')).toBe(0)
    expect(menuIndex(0, 4, 'ArrowUp')).toBe(3)
    expect(menuIndex(1, 4, 'End')).toBe(3)
    expect(menuIndex(3, 4, 'Home')).toBe(0)
    expect(menuIndex(3, 0, 'ArrowUp')).toBe(0)
  })
  it('opens upward near the bottom and stays within the viewport', () => {
    const position = menuPlacement({ left: 300, right: 360, top: 580, bottom: 610, width: 60 }, 375, 650)
    expect(position.up).toBe(true)
    expect(position.left + position.width).toBeLessThanOrEqual(367)
    expect(position.maxHeight).toBe(260)
  })
})
