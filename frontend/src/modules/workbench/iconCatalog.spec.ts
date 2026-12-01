import { describe, expect, it } from 'vitest'
import { nodeIcons } from '@/modules/nodes/nodeAppearance'
import { encodeIcon, iconCatalog, iconColorValue, parseIcon } from './iconCatalog'

describe('workspace icon encoding', () => {
  it('keeps sidebar iconCatalog and nodeAppearance icons aligned', () => {
    expect(nodeIcons.map((item) => item.key).sort()).toEqual(Object.keys(iconCatalog).sort())
  })

  it('round-trips a selected icon and its theme-aware color', () => {
    expect(parseIcon(encodeIcon('amber', 'database'))).toEqual({ iconKey: 'database', colorKey: 'amber' })
    expect(iconColorValue('amber')).toMatch(/^light-dark\(/)
  })

  it('retains known legacy glyphs and handles unknown keys safely', () => {
    expect(parseIcon('cpu', 'box')).toEqual({ iconKey: 'cpu', colorKey: null })
    expect(parseIcon('bad:code')).toEqual({ iconKey: 'code', colorKey: null })
    expect(parseIcon('violet:constructor', 'box')).toEqual({ iconKey: 'box', colorKey: 'violet' })
    expect(parseIcon('sky:globe:extra')).toEqual({ iconKey: 'layers', colorKey: null })
    expect(iconColorValue(null, 'var(--status-green)')).toBe('var(--status-green)')
  })
})
