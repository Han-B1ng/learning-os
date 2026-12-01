export type TrackpadSwipeMode = 'pan' | 'zoom'

export interface WheelSample {
  deltaX: number
  deltaY: number
  deltaMode: number
  ctrlKey: boolean
  metaKey: boolean
  timeStamp?: number
}

export type CanvasWheelAction =
  | { kind: 'pan'; dx: number; dy: number }
  | { kind: 'zoom'; factor: number }
  | { kind: 'noop' }

const LINE_HEIGHT_PX = 16
const PAGE_HEIGHT_PX = 400

export function normalizeWheelDelta(delta: number, deltaMode: number): number {
  if (!Number.isFinite(delta)) return 0
  if (deltaMode === 1) return delta * LINE_HEIGHT_PX
  if (deltaMode === 2) return delta * PAGE_HEIGHT_PX
  return delta
}

/**
 * Heuristic detector distinguishing macOS precision trackpad two-finger streams
 * from discrete external mouse scroll wheels.
 */
export function createWheelClassifier() {
  let lastTrackpadAt = -Infinity

  return function classifyWheel(sample: WheelSample, trackpadMode: TrackpadSwipeMode = 'pan'): CanvasWheelAction {
    const dx = normalizeWheelDelta(sample.deltaX, sample.deltaMode)
    const dy = normalizeWheelDelta(sample.deltaY, sample.deltaMode)
    if (dx === 0 && dy === 0) return { kind: 'noop' }

    // macOS trackpad pinch-to-zoom (ctrlKey=true) or explicit Cmd/Ctrl + wheel
    if (sample.ctrlKey || sample.metaKey) {
      const clamped = Math.max(-120, Math.min(120, dy))
      return { kind: 'zoom', factor: Math.exp(-clamped * 0.01) }
    }

    const now = typeof sample.timeStamp === 'number' && Number.isFinite(sample.timeStamp)
      ? sample.timeStamp
      : performance.now()

    const isPixelMode = sample.deltaMode === 0
    const hasHorizontal = Math.abs(dx) > 0
    const hasFractional = !Number.isInteger(sample.deltaX) || !Number.isInteger(sample.deltaY)
    const smallPixelStep = isPixelMode && Math.abs(dy) < 42
    const recentTrackpadStream = isPixelMode && now - lastTrackpadAt < 140

    const isTrackpad = isPixelMode && (hasHorizontal || hasFractional || smallPixelStep || recentTrackpadStream)
    if (isTrackpad) {
      lastTrackpadAt = now
      if (trackpadMode === 'pan') {
        return { kind: 'pan', dx: -dx, dy: -dy }
      }
      const dominant = Math.abs(dy) >= Math.abs(dx) ? dy : dx
      const clamped = Math.max(-100, Math.min(100, dominant))
      return { kind: 'zoom', factor: Math.exp(-clamped * 0.0028) }
    }

    // External discrete mouse scroll wheel -> damped exponential zoom
    const clamped = Math.max(-180, Math.min(180, dy))
    return { kind: 'zoom', factor: Math.exp(-clamped * 0.0022) }
  }
}
