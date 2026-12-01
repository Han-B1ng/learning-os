import { describe, expect, it } from 'vitest'
import { createWheelClassifier } from './wheelGesture'

describe('macOS trackpad and mouse wheel gesture classification', () => {
  it('treats macOS pinch-to-zoom (ctrlKey=true) as smooth exponential zoom', () => {
    const classify = createWheelClassifier()
    const zoomIn = classify({ deltaX: 0, deltaY: -12, deltaMode: 0, ctrlKey: true, metaKey: false, timeStamp: 10 })
    const zoomOut = classify({ deltaX: 0, deltaY: 12, deltaMode: 0, ctrlKey: true, metaKey: false, timeStamp: 26 })
    expect(zoomIn.kind).toBe('zoom')
    expect(zoomOut.kind).toBe('zoom')
    if (zoomIn.kind === 'zoom' && zoomOut.kind === 'zoom') {
      expect(zoomIn.factor).toBeGreaterThan(1)
      expect(zoomOut.factor).toBeLessThan(1)
      expect(zoomIn.factor * zoomOut.factor).toBeCloseTo(1, 5)
    }
  })

  it('pans canvas smoothly on macOS two-finger trackpad swipe by default', () => {
    const classify = createWheelClassifier()
    const first = classify({ deltaX: 14, deltaY: 22, deltaMode: 0, ctrlKey: false, metaKey: false, timeStamp: 100 })
    expect(first).toEqual({ kind: 'pan', dx: -14, dy: -22 })

    // Fast inertia follow-up frame with larger vertical delta stays in trackpad stream
    const inertia = classify({ deltaX: 0, deltaY: 68, deltaMode: 0, ctrlKey: false, metaKey: false, timeStamp: 116 })
    expect(inertia).toEqual({ kind: 'pan', dx: -0, dy: -68 })
  })

  it('supports damped zoom mode for two-finger trackpad when user prefers zoom', () => {
    const classify = createWheelClassifier()
    const step = classify({ deltaX: 0, deltaY: -18, deltaMode: 0, ctrlKey: false, metaKey: false, timeStamp: 10 }, 'zoom')
    expect(step.kind).toBe('zoom')
    if (step.kind === 'zoom') {
      expect(step.factor).toBeGreaterThan(1)
      expect(step.factor).toBeLessThan(1.1)
    }
  })

  it('zooms smoothly on external discrete mouse wheel ticks', () => {
    const classify = createWheelClassifier()
    const wheel = classify({ deltaX: 0, deltaY: -100, deltaMode: 0, ctrlKey: false, metaKey: false, timeStamp: 1000 })
    expect(wheel.kind).toBe('zoom')
    if (wheel.kind === 'zoom') {
      expect(wheel.factor).toBeGreaterThan(1.15)
      expect(wheel.factor).toBeLessThan(1.35)
    }
  })
})
