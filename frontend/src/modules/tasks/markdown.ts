import MarkdownIt from 'markdown-it'
import { parseWikilinkSegments } from './wikilinks'

export function safeHttpUrl(value: string): string | undefined {
  try {
    const url = new URL(value)
    if (url.protocol === 'https:' || url.protocol === 'http:') return url.href
  } catch {
    return undefined
  }
}

const markdown = new MarkdownIt({ html: false, linkify: false })
markdown.disable('image')
markdown.validateLink = (url) => Boolean(safeHttpUrl(url))
const escape = markdown.utils.escapeHtml
const taskReference = /\b[A-Z][A-Z0-9]{0,11}-\d+\b/g

type RefLookup = (value: string) => string | undefined

export function renderMarkdown(input: string, prefix: string, node: RefLookup, task: RefLookup) {
  const tokens = markdown.parse(input, {})
  const outline: { id: string; title: string; depth: number }[] = []
  let index = 0
  for (const [i, token] of tokens.entries()) {
    if (token.type === 'heading_open') {
      const depth = Number(token.tag.slice(1))
      if (depth > 3) {
        token.tag = 'h3'
        tokens[i + 2].tag = 'h3'
      }
      const id = prefix + '-' + ++index
      token.attrSet('id', id)
      const title = tokens[i + 1].children?.map((part) => part.content).join('') ?? ''
      if (depth === 2 || depth === 3) outline.push({ id, title, depth })
    }
    if (token.type !== 'inline') continue
    let linkDepth = 0
    for (const child of token.children ?? []) {
      if (child.type === 'link_open') linkDepth++
      if (child.type === 'link_close') linkDepth--
      if (child.type !== 'text' || linkDepth) continue
      const ref = (kind: 'node' | 'task', value: string, label: string) => {
        const id = (kind === 'node' ? node : task)(value)
        return id
          ? `<button type="button" class="wikilink-pill" data-ref-kind="${kind}" data-ref-id="${escape(id)}">${escape(label)}</button>`
          : `<span class="wikilink-pill is-unresolved">${escape(label)}</span>`
      }
      // Only this generated markup becomes an HTML token. All source text is escaped.
      child.type = 'html_inline'
      child.content = parseWikilinkSegments(child.content).map((segment) => {
        if (segment.type === 'link') return ref('node', segment.name, segment.raw)
        let output = ''
        let cursor = 0
        for (const match of segment.value.matchAll(taskReference)) {
          output += escape(segment.value.slice(cursor, match.index)) + ref('task', match[0], match[0])
          cursor = match.index + match[0].length
        }
        return output + escape(segment.value.slice(cursor))
      }).join('')
    }
  }
  return { html: markdown.renderer.render(tokens, markdown.options, {}), outline }
}
