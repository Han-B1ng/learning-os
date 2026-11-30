import { describe, expect, it } from 'vitest'
import { splitNodeDescription } from './nodeDescription'

describe('splitNodeDescription', () => {
  it('returns null summary and empty rest for blank input', () => {
    expect(splitNodeDescription(null)).toEqual({ summary: null, rest: '' })
    expect(splitNodeDescription('   \n\n  ')).toEqual({ summary: null, rest: '' })
  })

  it('extracts single-line description as summary with empty rest', () => {
    expect(splitNodeDescription('聚焦事务隔离、锁与 MVCC。')).toEqual({
      summary: '聚焦事务隔离、锁与 MVCC。',
      rest: '',
    })
  })

  it('removes summary paragraph from rest while preserving following markdown', () => {
    const input = '聚焦事务隔离、锁与 MVCC。\n\n## 核心主题\n- ACID\n- MVCC'
    expect(splitNodeDescription(input)).toEqual({
      summary: '聚焦事务隔离、锁与 MVCC。',
      rest: '## 核心主题\n- ACID\n- MVCC',
    })
  })

  it('keeps remaining lines of a multi-line first paragraph in rest', () => {
    const input = '首句定位说明。\n补充背景行。\n\n## 大纲\n- 项 1'
    expect(splitNodeDescription(input)).toEqual({
      summary: '首句定位说明。',
      rest: '补充背景行。\n\n## 大纲\n- 项 1',
    })
  })

  it('keeps full markdown in rest when there is no plain text paragraph', () => {
    const input = '## 大纲\n\n- 项 1\n- 项 2'
    expect(splitNodeDescription(input)).toEqual({
      summary: null,
      rest: '## 大纲\n\n- 项 1\n- 项 2',
    })
  })
})
