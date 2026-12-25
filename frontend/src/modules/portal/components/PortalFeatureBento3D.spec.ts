// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { usePortalLocale } from '../composables/usePortalLocale'
import PortalFeatureBento3D from './PortalFeatureBento3D.vue'

let app: App | undefined

function makeRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/register', component: { template: '<div />' } },
      { path: '/planning', component: { template: '<div />' } },
      { path: '/settings', component: { template: '<div />' } },
      { path: '/docs', component: { template: '<div />' } },
      { path: '/docs/mcp', component: { template: '<div />' } },
      { path: '/docs/auth', component: { template: '<div />' } },
      { path: '/docs/self-hosting', component: { template: '<div />' } },
      { path: '/docs/api', component: { template: '<div />' } },
    ],
  })
}

async function mountShowcase(isUnlocked = false) {
  const host = document.createElement('div')
  document.body.append(host)
  const router = makeRouter()
  await router.push('/docs')
  await router.isReady()

  app = createApp(PortalFeatureBento3D, { isUnlocked })
  app.use(router)
  app.mount(host)
  await nextTick()
  return host
}

beforeEach(() => {
  usePortalLocale().setLocale('zh')
})

afterEach(() => {
  app?.unmount()
  app = undefined
  document.body.replaceChildren()
  usePortalLocale().setLocale('zh')
})

describe('PortalFeatureBento3D', () => {
  it('renders the editorial header and all 6 asymmetric 3D showcase cards', async () => {
    const host = await mountShowcase(false)

    expect(host.querySelector('.b3d-title')?.textContent).toBe('新一代学习操作系统')
    expect(host.querySelector('.b3d-lead-link')?.getAttribute('href')).toBe('/docs')

    const cards = Array.from(host.querySelectorAll('article.b3d-card'))
    expect(cards).toHaveLength(6)

    const titles = cards.map((card) => card.querySelector('.b3d-card-title')?.textContent?.trim())
    expect(titles).toEqual([
      'Knowledge Graph',
      'Official Skill & Agent Memory',
      'Feynman Review',
      'Quick Capture & ⌘K',
      'Cycles & Digest',
      'Teams & Markdown Vault',
    ])

    // Verify 2 wide cards (Row 1 col 1 & Row 2 col 3) and 3D stages + vignette overlays
    expect(host.querySelectorAll('.b3d-card-wide')).toHaveLength(2)
    expect(host.querySelectorAll('.b3d-stage .b3d-scene')).toHaveLength(6)
    expect(host.querySelectorAll('.b3d-stage .b3d-vignette')).toHaveLength(6)
    // Verify 3-layer optical DoF background layers and foreground floating focal elements
    expect(host.querySelectorAll('.b3d-dof-bg')).toHaveLength(6)
    expect(host.querySelectorAll('.b3d-float')).toHaveLength(6)
  })

  it('switches headings and card subtitles reactively when toggling ZH / EN locale', async () => {
    const host = await mountShowcase(false)
    const { toggleLocale } = usePortalLocale()

    expect(host.querySelector('.b3d-title')?.textContent).toBe('新一代学习操作系统')
    expect(host.querySelector('[data-card="workbench"] .b3d-card-sub')?.textContent?.trim()).toBe(
      '无限层级知识树与局部拓扑',
    )

    toggleLocale()
    await nextTick()

    expect(host.querySelector('.b3d-title')?.textContent).toBe('The new Learning OS')
    expect(host.querySelector('[data-card="workbench"] .b3d-card-sub')?.textContent?.trim()).toBe(
      'Infinite hierarchy & local topology',
    )
    expect(host.querySelector('[data-card="mcp"] .b3d-card-sub')?.textContent?.trim()).toBe(
      'Structured read/write rules for Claude, Cursor & Codex',
    )

    toggleLocale()
    await nextTick()

    expect(host.querySelector('.b3d-title')?.textContent).toBe('新一代学习操作系统')
  })

  it('tracks pointer coordinates on card hover via requestAnimationFrame for optical sheen', async () => {
    const host = await mountShowcase(false)
    const card = host.querySelector<HTMLElement>('article.b3d-card[data-card="workbench"]')
    expect(card).not.toBeNull()

    card!.dispatchEvent(new MouseEvent('pointermove', { clientX: 120, clientY: 64, bubbles: true }))
    await new Promise<void>((resolve) => requestAnimationFrame(() => resolve()))
    await nextTick()

    expect(card!.style.getPropertyValue('--mx')).toBe('120px')
    expect(card!.style.getPropertyValue('--my')).toBe('64px')
  })

  it('routes guest CTAs to /register and preserves static docs & external release links', async () => {
    const host = await mountShowcase(false)

    const cardHref = (cardKey: string, selector: string) =>
      host.querySelector<HTMLAnchorElement>(`[data-card="${cardKey}"] ${selector}`)?.getAttribute('href')

    expect(cardHref('workbench', '.b3d-pill-btn')).toBe('/register')
    expect(cardHref('workbench', '.b3d-link-muted')).toBe('#stage')

    expect(cardHref('mcp', '.b3d-pill-btn')).toBe('/docs/mcp')
    expect(cardHref('mcp', '.b3d-link-muted')).toBe('/docs/mcp')

    expect(cardHref('feynman', '.b3d-pill-btn')).toBe('/register')
    expect(cardHref('feynman', '.b3d-link-muted')).toBe('/docs')

    const desktopLink = host.querySelector<HTMLAnchorElement>('[data-card="capture"] .b3d-pill-btn')
    expect(desktopLink?.getAttribute('href')).toBe('https://github.com/Han-B1ng/learning-os/releases/latest')
    expect(desktopLink?.getAttribute('target')).toBe('_blank')
    expect(cardHref('capture', '.b3d-link-muted')).toBe('/docs/self-hosting')

    expect(cardHref('cycles', '.b3d-pill-btn')).toBe('/register')
    expect(cardHref('cycles', '.b3d-link-muted')).toBe('#stage')

    expect(cardHref('teams', '.b3d-pill-btn')).toBe('/register')
    expect(cardHref('teams', '.b3d-link-muted')).toBe('/docs/api')
  })

  it('switches unlocked CTAs directly to authenticated workspace destinations', async () => {
    const host = await mountShowcase(true)

    const cardHref = (cardKey: string) =>
      host.querySelector<HTMLAnchorElement>(`[data-card="${cardKey}"] .b3d-pill-btn`)?.getAttribute('href')

    expect(cardHref('workbench')).toBe('/')
    expect(cardHref('feynman')).toBe('/docs/auth')
    expect(cardHref('cycles')).toBe('/planning')
    expect(cardHref('teams')).toBe('/settings')
  })
})
