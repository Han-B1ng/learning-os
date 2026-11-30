export function snoozePresets(now = new Date()) {
  const tomorrow = new Date(now)
  tomorrow.setDate(tomorrow.getDate() + 1)
  tomorrow.setHours(9, 0, 0, 0)

  const monday = new Date(now)
  monday.setDate(monday.getDate() + ((8 - monday.getDay()) % 7 || 7))
  monday.setHours(9, 0, 0, 0)
  return [
    { label: '明天早上', time: tomorrow.toISOString() },
    { label: '下周一', time: monday.toISOString() },
  ]
}

export function localFutureTime(value: string, now = Date.now()) {
  const date = new Date(value)
  return date.getTime() > now ? date.toISOString() : null
}
