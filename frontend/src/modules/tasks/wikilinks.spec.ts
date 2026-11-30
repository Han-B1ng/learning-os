import { describe, expect, it } from 'vitest'
import {
  detectWikilinkTrigger,
  insertWikilinkCompletion,
  parseWikilinkSegments,
} from './wikilinks'

describe('wikilinks parsing and completion', () => {
  it('parses multiple [[node]] links alongside plain text safely', () => {
    const segments = parseWikilinkSegments('参考 [[文件系统与日志]] 以及 [[SQL 深入]] 章节')
    expect(segments).toEqual([
      { type: 'text', value: '参考 ' },
      { type: 'link', raw: '[[文件系统与日志]]', name: '文件系统与日志' },
      { type: 'text', value: ' 以及 ' },
      { type: 'link', raw: '[[SQL 深入]]', name: 'SQL 深入' },
      { type: 'text', value: ' 章节' },
    ])
  })

  it('keeps XSS payloads as inert text/name strings without HTML interpretation', () => {
    const payload = '<script>alert(1)</script> [[<img src=x onerror=alert(1)>]]'
    const segments = parseWikilinkSegments(payload)
    expect(segments).toEqual([
      { type: 'text', value: '<script>alert(1)</script> ' },
      { type: 'link', raw: '[[<img src=x onerror=alert(1)>]]', name: '<img src=x onerror=alert(1)>' },
    ])
  })

  it('ignores empty brackets and unclosed brackets', () => {
    expect(parseWikilinkSegments('空 [[   ]] 与未闭合 [[SQL')).toEqual([
      { type: 'text', value: '空 [[   ]] 与未闭合 [[SQL' },
    ])
  })

  it('detects active [[ trigger before cursor and inserts completion cleanly', () => {
    const text = '关联到 [[SQ 板块'
    const trigger = detectWikilinkTrigger(text, 8)
    expect(trigger).toEqual({ start: 4, query: 'SQ' })

    const completed = insertWikilinkCompletion(text, trigger!.start, 8, 'SQL 深入')
    expect(completed.text).toBe('关联到 [[SQL 深入]] 板块')
    expect(completed.cursor).toBe(4 + '[[SQL 深入]]'.length)

    // Closed wikilink should not trigger
    expect(detectWikilinkTrigger('[[SQL 深入]] 后面', 12)).toBeNull()
  })
})
