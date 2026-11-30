import type { InboxTaskResponse, ListInboxParams } from './types'

export function isSnoozed(task: Pick<InboxTaskResponse, 'snoozedUntil'>, now = Date.now()) {
  return Boolean(task.snoozedUntil && Date.parse(task.snoozedUntil) > now)
}

export function updateInboxSnooze(
  items: InboxTaskResponse[],
  task: InboxTaskResponse,
  params: ListInboxParams,
  now?: number,
) {
  const matches = (!params.priority || params.priority === task.priority)
    && (params.includeSnoozed || !isSnoozed(task, now))
  if (!matches) return items.filter((item) => item.id !== task.id)
  if (items.some((item) => item.id === task.id)) {
    return items.map((item) => item.id === task.id ? task : item)
  }
  return [...items, task].sort((a, b) =>
    a.sort - b.sort || Date.parse(a.createdAt) - Date.parse(b.createdAt) || a.id.localeCompare(b.id),
  )
}
