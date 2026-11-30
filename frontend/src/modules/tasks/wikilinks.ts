export type WikilinkSegment =
  | { type: 'text'; value: string }
  | { type: 'link'; raw: string; name: string }

export interface WikilinkTrigger {
  start: number
  query: string
}

const WIKILINK_RE = /\[\[([^\[\]\r\n]+?)\]\]/g

export function parseWikilinkSegments(input: string | null | undefined): WikilinkSegment[] {
  if (!input) return []
  const segments: WikilinkSegment[] = []
  let lastIndex = 0
  WIKILINK_RE.lastIndex = 0

  let match: RegExpExecArray | null
  while ((match = WIKILINK_RE.exec(input)) !== null) {
    const start = match.index
    const raw = match[0]
    const name = match[1].trim()

    if (!name) continue

    if (start > lastIndex) {
      segments.push({ type: 'text', value: input.slice(lastIndex, start) })
    }
    segments.push({ type: 'link', raw, name })
    lastIndex = start + raw.length
  }

  if (lastIndex < input.length) {
    segments.push({ type: 'text', value: input.slice(lastIndex) })
  }

  return segments
}

export function detectWikilinkTrigger(text: string, cursorPos: number): WikilinkTrigger | null {
  if (cursorPos < 2 || cursorPos > text.length) return null
  const before = text.slice(0, cursorPos)
  const openIndex = before.lastIndexOf('[[')
  if (openIndex === -1) return null

  const between = before.slice(openIndex + 2)
  if (between.includes(']]') || between.includes('[') || between.includes('\n')) {
    return null
  }
  return { start: openIndex, query: between }
}

export function insertWikilinkCompletion(
  text: string,
  start: number,
  cursorPos: number,
  nodeName: string,
): { text: string; cursor: number } {
  const inserted = `[[${nodeName}]]`
  const nextText = text.slice(0, start) + inserted + text.slice(cursorPos)
  return { text: nextText, cursor: start + inserted.length }
}
