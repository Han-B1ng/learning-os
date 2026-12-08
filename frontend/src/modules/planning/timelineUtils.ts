import type {
  CycleStatus,
  ISODate,
  LearningCycleResponse,
  LearningMilestoneResponse,
  ReviewOutcome,
  TaskResponse,
} from '@/api/types'

const MS_PER_DAY = 86_400_000

export function todayIsoDate(now = new Date()): ISODate {
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export function addDaysIsoDate(baseIso: ISODate, days: number): ISODate {
  const [y, m, d] = baseIso.split('-').map(Number)
  const dt = new Date(Date.UTC(y, m - 1, d + days))
  return dt.toISOString().slice(0, 10)
}

export function parseIsoDay(iso: ISODate): number {
  const [y, m, d] = iso.split('-').map(Number)
  return Math.floor(Date.UTC(y, m - 1, d) / MS_PER_DAY)
}

export interface TimelineWindow {
  startDay: number
  endDay: number
  totalDays: number
  todayPct: number | null
  ticks: Array<{ label: string; leftPct: number }>
}

export function computeTimelineWindow(
  cycles: LearningCycleResponse[],
  milestones: LearningMilestoneResponse[],
  tasks: TaskResponse[],
  todayIso: ISODate = todayIsoDate(),
): TimelineWindow {
  const todayDay = parseIsoDay(todayIso)
  const points: number[] = [todayDay]

  for (const cycle of cycles) {
    points.push(parseIsoDay(cycle.startDate), parseIsoDay(cycle.endDate))
  }
  for (const milestone of milestones) {
    if (milestone.targetDate) points.push(parseIsoDay(milestone.targetDate))
  }
  for (const task of tasks) {
    if (task.startDate) points.push(parseIsoDay(task.startDate))
    if (task.dueDate) points.push(parseIsoDay(task.dueDate))
  }

  let minDay = Math.min(...points) - 2
  let maxDay = Math.max(...points) + 4
  if (maxDay - minDay < 14) {
    maxDay = minDay + 14
  }
  const totalDays = Math.max(1, maxDay - minDay)

  const todayPct = ((todayDay - minDay) / totalDays) * 100
  const tickCount = 6
  const ticks: Array<{ label: string; leftPct: number }> = []
  for (let i = 0; i <= tickCount; i++) {
    const day = Math.round(minDay + (totalDays * i) / tickCount)
    const dt = new Date(day * MS_PER_DAY)
    const label = `${dt.getUTCMonth() + 1}/${dt.getUTCDate()}`
    ticks.push({ label, leftPct: (i / tickCount) * 100 })
  }

  return {
    startDay: minDay,
    endDay: maxDay,
    totalDays,
    todayPct: todayPct >= 0 && todayPct <= 100 ? todayPct : null,
    ticks,
  }
}

export function computeSpanPercent(
  window: TimelineWindow,
  startIso: ISODate | null,
  endIso: ISODate | null,
): { leftPct: number; widthPct: number } | null {
  if (!startIso && !endIso) return null
  const s = parseIsoDay(startIso ?? endIso!)
  const e = parseIsoDay(endIso ?? startIso!)
  const clampedStart = Math.max(window.startDay, Math.min(window.endDay, s))
  const clampedEnd = Math.max(clampedStart, Math.min(window.endDay, e))
  const leftPct = ((clampedStart - window.startDay) / window.totalDays) * 100
  const rawWidth = ((clampedEnd - clampedStart + 1) / window.totalDays) * 100
  const widthPct = Math.max(2, Math.min(100 - leftPct, rawWidth))
  return { leftPct, widthPct }
}

export const CYCLE_STATUS_META: Record<CycleStatus, { label: string; tone: string }> = {
  active: { label: '进行中', tone: 'blue' },
  upcoming: { label: '待开启', tone: 'purple' },
  completed: { label: '已结束', tone: 'green' },
}

export const REVIEW_OUTCOME_META: Record<ReviewOutcome, { label: string; shortLabel: string; tone: string }> = {
  solid: { label: '稳固 Solid', shortLabel: '稳固', tone: 'green' },
  fuzzy: { label: '模糊 Fuzzy', shortLabel: '模糊', tone: 'yellow' },
  revisit: { label: '需重学 Revisit', shortLabel: '需重学', tone: 'red' },
}
