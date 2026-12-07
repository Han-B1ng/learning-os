import { describe, expect, it } from 'vitest'
import { inferResourceUrl } from './resourceUrl'

describe('inferResourceUrl', () => {
  it('uses the repository, decoded last path segment or bare host', () => {
    expect(inferResourceUrl('https://github.com/vuejs/core/issues/42')?.title).toBe('vuejs/core · GitHub')
    expect(inferResourceUrl('https://example.com/guides/%E6%95%B0%E6%8D%AE%E5%BA%93-intro.md')?.title).toBe('数据库 intro · example.com')
    expect(inferResourceUrl('https://example.com/postgresql-transaction-pooling')?.title).toBe('postgresql transaction pooling · example.com')
    expect(inferResourceUrl(' https://dev.mysql.com/ ')?.title).toBe('dev.mysql.com')
    expect(inferResourceUrl('https://example.com/%FF')?.title).toBe('%FF · example.com')
  })

  it.each(['notion.so', 'notion.site', 'feishu.cn', 'larksuite.com', 'yuque.com', 'wolai.com', 'docs.google.com', 'obsidian.md'])(
    'recognizes notes on %s and its subdomains', (domain) => {
      expect(inferResourceUrl('https://' + domain)?.resourceType).toBe('note')
      expect(inferResourceUrl('https://team.' + domain)?.resourceType).toBe('note')
      expect(inferResourceUrl('https://' + domain + '.example.com')?.resourceType).toBe('link')
    },
  )

  it('rejects unsafe and incomplete addresses', () => {
    expect(inferResourceUrl('javascript:alert(1)')).toBeUndefined()
    expect(inferResourceUrl('https://')).toBeUndefined()
    expect(inferResourceUrl('file:///tmp/resource')).toBeUndefined()
  })
})
