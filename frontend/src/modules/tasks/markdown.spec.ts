import { describe, it, expect } from 'vitest'
import { renderMarkdown, safeHttpUrl } from './markdown'

const render = (value: string) => renderMarkdown(value, 'test', (name) => name === '索引' ? 'node-1' : undefined,
  (id) => id === 'LOS-016' ? 'task-1' : undefined)

describe('learning Markdown', () => {
  it('renders structural Markdown and scope-resolved references', () => {
    const { html, outline } = render('## 学习目标\n\n1. **重点**，*解释* [[索引]] 和 LOS-016\n\n- **笔记**\n\n> 引用\n\n`LOS-016`\n\n```js\nconst ref = "[[索引]]"\n```')
    for (const tag of ['<ol>', '<ul>', '<strong>', '<em>', '<blockquote>', '<pre>']) expect(html).toContain(tag)
    expect(outline).toEqual([{ id: 'test-1', title: '学习目标', depth: 2 }])
    expect(html).toContain('data-ref-id="node-1"')
    expect(html).toContain('data-ref-id="task-1"')
    expect(html.match(/data-ref-id=/g)).toHaveLength(2)
  })

  it('escapes HTML and rejects unsafe, relative and protocol-relative destinations', () => {
    const { html } = render('<img src=x onerror=alert(1)>\n\n[x](javascript:alert%281%29) [bad](data:text/html,boom) [relative](/x) [scheme](//example.com/x) [safe](https://example.com)')
    expect(html).toContain('&lt;img ')
    expect(html.match(/href=/g)).toHaveLength(1)
    expect(html).toContain('href="https://example.com"')
    expect(safeHttpUrl('file:///tmp/example')).toBeUndefined()
  })

  it('escapes even resolver output and leaves a missing reference inert', () => {
    const { html } = renderMarkdown('[[索引]] [[<svg>]]', 'test', (name) => name === '索引' ? '" onclick="x' : undefined, () => undefined)
    expect(html).toContain('data-ref-id="&quot; onclick=&quot;x"')
    expect(html).toContain('is-unresolved">[[&lt;svg&gt;]]')
    expect(html).not.toContain('<svg>')
  })
})
