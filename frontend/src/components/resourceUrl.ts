import { safeHttpUrl } from '@/modules/tasks/markdown'

const noteHosts = [
  'notion.so', 'notion.site', 'feishu.cn', 'larksuite.com',
  'yuque.com', 'wolai.com', 'docs.google.com', 'obsidian.md',
]

export interface ResourceDraft {
  url: string
  title: string
  resourceType: 'link' | 'note'
}

function decode(segment: string) {
  try {
    return decodeURIComponent(segment)
  } catch {
    return segment
  }
}

export function inferResourceUrl(value: string): ResourceDraft | undefined {
  const url = safeHttpUrl(value.trim())
  if (!url || url.length > 2048) return
  const { hostname, pathname } = new URL(url)
  const host = hostname.replace(/^www\./, '')
  const resourceType = noteHosts.some((domain) => host === domain || host.endsWith('.' + domain)) ? 'note' : 'link'
  const parts = pathname.split('/').filter(Boolean).map(decode)
  const last = parts.at(-1) ?? ''
  const readable = last
    .replace(/\.(?:html?|md|pdf)$/i, '')
    .replace(/[-_][0-9a-f]{32}$/i, '')
    .replace(/[-_]+/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
  const opaque = /^(?:\d+|[0-9a-f-]{24,})$/i.test(last)
    || (/^[A-Za-z0-9_-]{25,}$/.test(last) && /[A-Z]/.test(last) && /[a-z]/.test(last) && /\d/.test(last))
  const generic = /^(?:edit|view|index)$/i.test(readable)
  const title = host === 'github.com' && parts.length >= 2 ? parts.slice(0, 2).join('/') + ' · GitHub'
    : (readable && !opaque && !generic ? readable + ' · ' + host : host)
  return { title: title.slice(0, 200), url, resourceType }
}
