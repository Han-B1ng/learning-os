import { describe, expect, it } from 'vitest'
import { isSnoozed, updateInboxSnooze } from './snoozeCache'
import type { InboxTaskResponse } from './types'

const now = Date.parse('2026-11-30T01:00:00Z')
const later = '2026-12-01T01:00:00Z'

function item(id: string): InboxTaskResponse {
  return {
    id, workspaceId: 'ws', nodeId: null, nodeName: null, parentTaskId: null, identifier: 'LOS-1',
    taskNumber: 1, statusId: 'backlog',
    title: id, description: null, priority: 'high', startDate: null, dueDate: null, snoozedUntil: null,
    isBlocked: false, sort: 0, version: 1,
    createdAt: '2026-11-30T00:00:00Z', updatedAt: '2026-11-30T00:00:00Z',
  }
}

describe('Inbox snooze projections', () => {
  const a = item('a')
  const b = item('b')
  const postponed = { ...a, snoozedUntil: later }

  it('removes a postponed row from the active list and patches the inclusive cache without mutating a snapshot', () => {
    const snapshot = [a, b]
    expect(updateInboxSnooze(snapshot, postponed, {}, now)).toEqual([b])
    expect(updateInboxSnooze(snapshot, postponed, { includeSnoozed: true }, now)).toEqual([postponed, b])
    expect(snapshot[0]?.snoozedUntil).toBeNull()
  })

  it('reinstates a restored or rolled-back task without duplicating it or affecting another task', () => {
    expect(updateInboxSnooze([b], a, {}, now)).toEqual([a, b])
    expect(updateInboxSnooze([postponed, b], a, { includeSnoozed: true }, now)).toEqual([a, b])
    expect(updateInboxSnooze([b], a, { priority: 'low' }, now)).toEqual([b])
  })

  it('includes a task at its exact wake time', () => {
    expect(isSnoozed(postponed, now)).toBe(true)
    expect(isSnoozed(postponed, Date.parse(later))).toBe(false)
  })
})
