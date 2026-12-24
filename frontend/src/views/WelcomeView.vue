<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowRight,
  BookOpen,
  Check,
  Copy,
  Download,
  KeyRound,
  Monitor,
  Terminal,
  UserPlus,
} from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import '@/modules/portal/portal.css'
import PortalFeatureBento3D from '@/modules/portal/components/PortalFeatureBento3D.vue'
import PortalFooter from '@/modules/portal/components/PortalFooter.vue'
import PortalTopBar from '@/modules/portal/components/PortalTopBar.vue'
import PortalWorkbenchShowcase from '@/modules/portal/components/PortalWorkbenchShowcase.vue'
import { useMotionBudget } from '@/modules/portal/composables/useMotionBudget'
import { usePortalLocale } from '@/modules/portal/composables/usePortalLocale'
import { usePortalTheme } from '@/modules/portal/composables/usePortalTheme'
import { useScrollReveal } from '@/modules/portal/composables/useScrollReveal'
import { moveSpotlight } from '@/modules/portal/composables/useSpotlight'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const root = ref<HTMLElement>()
const session = useOwnerSessionStore()
const { isEn } = usePortalLocale()
const { portalTheme } = usePortalTheme()
const motionIdle = useMotionBudget(root)
useScrollReveal(root)

const isUnlocked = computed(() => session.phase === 'unlocked')
const currentOrigin = computed(() =>
  typeof window !== 'undefined' && window.location?.origin
    ? window.location.origin
    : 'https://learning.example.com',
)

const topbarLinks = computed(() =>
  isEn.value
    ? [
        { label: 'Workbench', href: '#stage' },
        { label: 'Capabilities', href: '#capabilities' },
        { label: 'AI & MCP', href: '#ai-mcp' },
        { label: 'Desktop', href: '#desktop-download' },
        { label: 'Security', href: '#security' },
        { label: 'Docs', to: '/docs' },
      ]
    : [
        { label: '工作台', href: '#stage' },
        { label: '核心能力', href: '#capabilities' },
        { label: 'AI & MCP', href: '#ai-mcp' },
        { label: '桌面端', href: '#desktop-download' },
        { label: '安全架构', href: '#security' },
        { label: '开发者文档', to: '/docs' },
      ],
)

const DESKTOP_RELEASE_URL = 'https://github.com/Han-B1ng/learning-os/releases/latest'

const mcpMetrics = computed(() =>
  isEn.value
    ? [
        { value: '31', unit: 'Scoped Tools', desc: 'Workspace-scoped tokens' },
        { value: '< 50ms', unit: 'SSE Sync', desc: 'Live SSE write-back' },
        { value: '0', unit: 'Bridge Required', desc: 'Native Streamable HTTP' },
      ]
    : [
        { value: '31', unit: 'Scoped Tools', desc: '最小权限令牌绑定工作区' },
        { value: '< 50ms', unit: 'SSE Sync', desc: 'AI 写入实时回推工作台' },
        { value: '0', unit: 'Bridge Required', desc: '原生 Streamable HTTP 直连' },
      ],
)

const securityBaseline = computed(() =>
  isEn.value
    ? [
        {
          index: '01',
          code: 'JWT Rotation',
          title: 'Multi-user JWT & Revocable Sessions',
          detail: 'Short-lived HS256 tokens with persisted refresh rotation and instant replay revocation.',
        },
        {
          index: '02',
          code: '0ms Eviction',
          title: 'Instant Session Eviction',
          detail: 'Sign-out, password reset, or device kick immediately evicts hot cache and drops SSE streams.',
        },
        {
          index: '03',
          code: 'Modulith Isolation',
          title: 'Modulith & Tenant Isolation',
          detail: 'Enforced Spring Modulith boundaries backed by PostgreSQL composite foreign keys.',
        },
        {
          index: '04',
          code: 'AES-256-GCM',
          title: 'Encrypted Credentials & Egress Guard',
          detail: 'External tokens are stored with random-IV AES-256-GCM behind strict HTTPS allowlists.',
        },
      ]
    : [
        {
          index: '01',
          code: 'JWT Rotation',
          title: '多用户 JWT + 可吊销会话',
          detail: 'HS256 短期令牌配合持久化 Refresh Rotation，重放即触发整族熔断。',
        },
        {
          index: '02',
          code: '0ms Eviction',
          title: '即时踢下线与缓存驱逐',
          detail: '登出、改密或踢设备即刻驱逐热缓存并断开所有 SSE 长连接。',
        },
        {
          index: '03',
          code: 'Modulith Isolation',
          title: '模块边界与租户强隔离',
          detail: '十大 Spring Modulith 业务边界受单测守护，PostgreSQL 复合外键防跨空间越权。',
        },
        {
          index: '04',
          code: 'AES-256-GCM',
          title: '凭据加密与出站白名单',
          detail: '外部凭据采用随机 IV 加密落库，所有出站请求严格校验 HTTPS 域名白名单。',
        },
      ],
)

type McpClientTab = 'claude' | 'cursor' | 'http'

const mcpClientTabs: Array<{ id: McpClientTab; label: string; meta: string }> = [
  { id: 'claude', label: 'Claude Code CLI', meta: 'BASH · CLAUDE CLI' },
  { id: 'cursor', label: 'Cursor & Windsurf', meta: 'MCP.JSON · AUTO ORIGIN' },
  { id: 'http', label: 'Codex & HTTP', meta: 'STREAMABLE HTTP · CURL' },
]

const activeMcpTab = ref<McpClientTab>('claude')
const copiedMcp = ref(false)

const mcpSnippet = computed(() => {
  const origin = currentOrigin.value
  if (activeMcpTab.value === 'claude') {
    return `claude mcp add --transport http learning-os \\\n  "${origin}/mcp" \\\n  --header "Authorization: Bearer los_mcp_your_token_here"`
  }
  if (activeMcpTab.value === 'cursor') {
    return JSON.stringify(
      {
        mcpServers: {
          'learning-os': {
            url: `${origin}/mcp`,
            headers: {
              Authorization: 'Bearer los_mcp_your_token_here',
            },
          },
        },
      },
      null,
      2,
    )
  }
  return `curl -X POST "${origin}/mcp" \\\n  -H "Authorization: Bearer los_mcp_your_token_here" \\\n  -H "Content-Type: application/json" \\\n  -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'`
})

const activeMcpMeta = computed(
  () => mcpClientTabs.find((tab) => tab.id === activeMcpTab.value)?.meta ?? 'MCP',
)

async function copyMcpConfig() {
  try {
    await navigator.clipboard.writeText(mcpSnippet.value)
    copiedMcp.value = true
    window.setTimeout(() => {
      copiedMcp.value = false
    }, 1800)
  } catch {
    // Clipboard access might be unavailable in restricted contexts.
  }
}
</script>

<template>
  <div
    ref="root"
    class="portal-shell"
    :data-portal-theme="portalTheme"
    :class="{ 'is-motion-idle': motionIdle }"
  >
    <div class="atmosphere" aria-hidden="true" />

    <PortalTopBar
      subtitle="PERSONAL LEARNING OS · V3.7"
      scrolled-subtitle="CAPTURE · GRAPH · CYCLES · MCP"
      :nav-links="topbarLinks"
    />

    <main class="lp-main">
      <!-- HERO + CNC METAL BASE WORKBENCH -->
      <section id="stage" class="portal-layout lp-hero">
        <div class="lp-hero-head">
          <a href="#capabilities" class="lp-release-pill">
            <span class="lp-release-dot" aria-hidden="true" />
            <span>
              {{
                isEn
                  ? 'V3.7 · Spaced Review · Obsidian Import · Desktop'
                  : 'V3.7 · 艾宾浩斯温习 · Obsidian 导入 · 桌面端'
              }}
            </span>
            <span class="lp-release-arrow" aria-hidden="true">→</span>
          </a>

          <h1 class="lp-hero-title">
            <template v-if="isEn">
              Turn fleeting insights into<br />
              <span class="portal-mark">structured, lasting knowledge</span>
            </template>
            <template v-else>
              把每一次灵光乍现，<br />
              沉淀为<span class="portal-mark">清晰可控的知识体系</span>
            </template>
          </h1>

          <p class="lp-hero-desc">
            {{
              isEn
                ? 'A personal learning operating system built for long-term thinkers and AI-native workflows.'
                : '面向长期学习者与 AI 协作时代的个人学习操作系统，让捕获、梳理与复习在同一工作台自然流转。'
            }}
          </p>

          <div class="lp-hero-ctas">
            <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary portal-btn-lg">
              {{ isEn ? 'Open Workspace' : '进入工作台' }} <ArrowRight class="size-4" />
            </RouterLink>
            <template v-else>
              <RouterLink to="/register" class="portal-btn-primary portal-btn-lg">
                <UserPlus class="size-4" /> {{ isEn ? 'Join with Invite' : '凭邀请码注册' }}
              </RouterLink>
              <RouterLink to="/login" class="portal-btn-secondary portal-btn-lg">
                <KeyRound class="size-4" /> {{ isEn ? 'Sign in' : '账号登录' }}
              </RouterLink>
            </template>
            <RouterLink to="/docs" class="portal-btn-ghost portal-btn-lg">
              <BookOpen class="size-4" /> {{ isEn ? 'Documentation →' : '开发者文档 →' }}
            </RouterLink>
          </div>
        </div>

        <!-- CNC Beveled Metal Tray around 1:1 Interactive Workbench -->
        <div class="lp-tray-stage">
          <div class="lp-tray-halo" aria-hidden="true" />
          <div class="lp-tray-shell">
            <div class="lp-tray-bevel" aria-hidden="true" />
            <div class="lp-tray-body">
              <PortalWorkbenchShowcase />
            </div>
          </div>
          <div class="lp-tray-fade" aria-hidden="true" />
        </div>
      </section>

      <!-- 01 / CAPABILITIES (2×3 MACHINED METAL 3D OPTICAL BAYS) -->
      <section id="capabilities" class="portal-chapter lp-chapter" data-reveal>
        <div class="section-bar">
          <div class="portal-layout section-bar-inner">
            <span class="section-index">01 /</span>
            <span class="section-bar-title">CAPABILITIES</span>
          </div>
        </div>
        <div class="portal-layout">
          <PortalFeatureBento3D :is-unlocked="isUnlocked" />
        </div>
      </section>

      <!-- 02 / AI NATIVE MCP -->
      <section id="ai-mcp" class="portal-chapter lp-chapter" data-reveal>
        <div class="section-bar">
          <div class="portal-layout section-bar-inner">
            <span class="section-index">02 /</span>
            <span class="section-bar-title">AI NATIVE MCP</span>
          </div>
        </div>

        <div class="portal-layout lp-mcp-split">
          <div class="lp-mcp-copy">
            <h2 class="lp-section-title">
              {{ isEn ? 'Connect in one line' : '一行命令，直连原生 MCP 端点' }}
            </h2>
            <p class="lp-section-lead">
              <template v-if="isEn">
                Mint a scoped <code>los_mcp_*</code> token in <code>/settings/ai-connections</code> and paste below.
              </template>
              <template v-else>
                在 <code>/settings/ai-connections</code> 签发 <code>los_mcp_*</code> 令牌，粘贴下方配置即可接入。
              </template>
            </p>

            <dl class="lp-mcp-metrics">
              <div v-for="metric in mcpMetrics" :key="metric.unit" class="lp-metric-cell">
                <dt class="lp-metric-value portal-mark">{{ metric.value }}</dt>
                <dd class="lp-metric-unit">{{ metric.unit }}</dd>
                <dd class="lp-metric-desc">{{ metric.desc }}</dd>
              </div>
            </dl>

            <div class="lp-mcp-actions">
              <RouterLink to="/docs/mcp" class="portal-btn-primary">
                <Terminal class="size-4" /> {{ isEn ? 'MCP Guide' : 'MCP 接入文档' }}
              </RouterLink>
              <RouterLink to="/docs/api" class="portal-btn-secondary">
                {{ isEn ? 'OpenAPI Reference' : 'OpenAPI 字典' }}
              </RouterLink>
            </div>
          </div>

          <div class="lp-mcp-terminal-wrap">
            <div class="lp-terminal">
              <div class="lp-terminal-bar">
                <div class="lp-terminal-lights" aria-hidden="true">
                  <span /><span /><span />
                </div>
                <div
                  class="lp-code-tabs"
                  role="tablist"
                  :aria-label="isEn ? 'MCP client configuration tabs' : 'MCP 客户端配置切换'"
                >
                  <button
                    v-for="tab in mcpClientTabs"
                    :key="tab.id"
                    type="button"
                    role="tab"
                    class="lp-code-tab"
                    :class="{ 'is-active': activeMcpTab === tab.id }"
                    :aria-selected="activeMcpTab === tab.id"
                    @click="activeMcpTab = tab.id"
                  >
                    {{ tab.label }}
                  </button>
                </div>
              </div>

              <div class="lp-terminal-meta">
                <span class="portal-micro">{{ activeMcpMeta }}</span>
                <button type="button" class="lp-copy-btn" @click="copyMcpConfig">
                  <Check v-if="copiedMcp" class="size-3.5" />
                  <Copy v-else class="size-3.5" />
                  <span>{{ copiedMcp ? (isEn ? 'Copied' : '已复制') : (isEn ? 'Copy' : '复制配置') }}</span>
                </button>
              </div>

              <pre class="lp-code-pre"><code>{{ mcpSnippet }}</code></pre>
            </div>
          </div>
        </div>
      </section>

      <!-- 03 / DESKTOP & SECURITY -->
      <section class="portal-chapter lp-chapter" data-reveal>
        <div class="section-bar">
          <div class="portal-layout section-bar-inner">
            <span class="section-index">03 /</span>
            <span class="section-bar-title">DESKTOP &amp; SECURITY</span>
          </div>
        </div>

        <div class="portal-layout">
          <!-- 1-Line Machined Metal Desktop Utility Bar -->
          <div id="desktop-download" class="lp-desktop-bar">
            <div class="lp-desktop-bar-meta">
              <span class="lp-desktop-badge">Tauri v2 Native App</span>
              <span class="lp-desktop-note">
                {{ isEn ? 'Native desktop installers' : '轻量原生桌面客户端' }}
              </span>
            </div>

            <div class="lp-desktop-actions">
              <a
                :href="DESKTOP_RELEASE_URL"
                target="_blank"
                rel="noopener noreferrer"
                class="portal-btn-primary lp-desktop-btn"
              >
                <Download class="size-3.5" /> macOS (.dmg)
              </a>
              <a
                :href="DESKTOP_RELEASE_URL"
                target="_blank"
                rel="noopener noreferrer"
                class="portal-btn-secondary lp-desktop-btn"
              >
                <Monitor class="size-3.5" /> Windows (.msi / .exe)
              </a>
            </div>
          </div>

          <!-- Zero-Trust Engineering Baseline (4 CNC Machined Metal Cards) -->
          <div id="security" class="lp-sec-band">
            <div class="lp-sec-head">
              <h2 class="lp-sec-heading">
                {{ isEn ? 'Zero-trust engineering baseline' : '面向多用户与自托管的工程安全基线' }}
              </h2>
              <span class="portal-micro">SPRING BOOT 3.4 · POSTGRESQL 16</span>
            </div>

            <div class="lp-sec-grid">
              <article
                v-for="item in securityBaseline"
                :key="item.index"
                class="lp-sec-card"
                @pointermove="moveSpotlight"
              >
                <div class="lp-sec-meta">
                  <span class="lp-sec-code">{{ item.index }} {{ item.code }}</span>
                  <span class="lp-sec-dot" aria-hidden="true" />
                </div>
                <h3>{{ item.title }}</h3>
                <p>{{ item.detail }}</p>
              </article>
            </div>
          </div>
        </div>
      </section>

      <!-- CLOSING MACHINED METAL HERO PLAQUE -->
      <section class="portal-layout lp-closing-wrap" data-reveal>
        <div class="lp-closing-plaque">
          <div class="lp-finale-glow" aria-hidden="true" />
          <div class="lp-finale-inner">
            <span class="portal-micro">INVITE ONLY · READY IN SECONDS</span>
            <h2 class="lp-finale-title">
              {{ isEn ? 'Build your personal learning OS' : '开始构建你的长期学习操作系统' }}
            </h2>
            <div class="lp-finale-actions">
              <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary portal-btn-lg">
                {{ isEn ? 'Open Workspace' : '进入工作台' }} <ArrowRight class="size-4" />
              </RouterLink>
              <RouterLink v-else to="/register" class="portal-btn-primary portal-btn-lg">
                <UserPlus class="size-4" /> {{ isEn ? 'Join with Invite' : '凭邀请码注册' }}
              </RouterLink>
            </div>
          </div>
        </div>
      </section>
    </main>

    <PortalFooter />
  </div>
</template>

<style scoped>
.lp-main {
  flex: 1;
}

/* ============================================================================
   HERO & CNC BEVELED METAL WORKBENCH TRAY
   ============================================================================ */
.lp-hero {
  padding-block: clamp(36px, 5.5vw, 68px) 48px;
}

.lp-hero-head {
  max-width: 760px;
  margin-inline: auto;
  text-align: center;
}

/* Machined Metal Nameplate Pill */
.lp-release-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  color: var(--p-muted);
  font-size: 12px;
  font-weight: 500;
  letter-spacing: -0.005em;
  text-decoration: none;
  box-shadow: var(--p-inset), 0 8px 20px var(--p-shadow);
  transition: border-color 0.2s ease, transform 0.2s ease, color 0.2s ease;
}

.lp-release-pill:hover {
  border-color: var(--p-faint);
  color: var(--p-text);
  transform: translateY(-1px);
}

.lp-release-dot {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: var(--p-status-ok);
  box-shadow: 0 0 8px color-mix(in srgb, var(--p-status-ok) 65%, transparent);
  flex: none;
}

.lp-release-arrow {
  color: var(--p-faint);
  transition: transform 0.2s ease, color 0.2s ease;
}

.lp-release-pill:hover .lp-release-arrow {
  transform: translateX(2px);
  color: var(--p-text);
}

.lp-hero-title {
  margin: 22px 0 0;
  font-size: clamp(34px, 4.9vw, 56px);
  line-height: 1.14;
  font-weight: 680;
  letter-spacing: -0.032em;
  color: var(--p-text);
}

.lp-hero-desc {
  margin: 18px auto 0;
  max-width: 52ch;
  font-size: 14.5px;
  line-height: 1.7;
  color: var(--p-muted);
}

.lp-hero-ctas {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 28px;
}

/* CNC Beveled Metal Tray around PortalWorkbenchShowcase */
.lp-tray-stage {
  position: relative;
  margin-top: 44px;
}

.lp-tray-halo {
  position: absolute;
  left: 50%;
  top: -40px;
  transform: translateX(-50%);
  width: min(880px, 92%);
  height: 180px;
  pointer-events: none;
  z-index: 0;
  background: radial-gradient(
    ellipse 64% 56% at 50% 42%,
    color-mix(in srgb, var(--p-text) 8%, transparent),
    transparent 74%
  );
}

.lp-tray-shell {
  position: relative;
  z-index: 2;
  padding: 10px;
  border-radius: 18px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 26px 64px var(--p-shadow);
  overflow: hidden;
}

.lp-tray-bevel {
  position: absolute;
  inset: 0 18% auto;
  height: 1px;
  z-index: 3;
  pointer-events: none;
  background: linear-gradient(
    90deg,
    transparent,
    var(--p-rim-light) 30%,
    color-mix(in srgb, var(--p-text) 32%, transparent) 50%,
    var(--p-rim-light) 70%,
    transparent
  );
}

.lp-tray-body {
  position: relative;
  z-index: 2;
  border-radius: 12px;
  overflow: hidden;
}

.lp-tray-fade {
  position: relative;
  z-index: 3;
  height: 44px;
  margin-top: -36px;
  pointer-events: none;
  background: linear-gradient(
    180deg,
    transparent 0%,
    color-mix(in srgb, var(--p-bg) 78%, transparent) 62%,
    var(--p-bg) 100%
  );
}

/* ============================================================================
   BELOW-THE-FOLD CHAPTERS & CONTENT-VISIBILITY BUDGET
   ============================================================================ */
.lp-chapter {
  scroll-margin-top: 84px;
  content-visibility: auto;
  contain-intrinsic-size: auto 620px;
}

/* ============================================================================
   02 / AI NATIVE MCP — MACHINED METRICS & BRUSHED METAL TERMINAL
   ============================================================================ */
.lp-mcp-split {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.08fr);
  gap: 28px;
  align-items: center;
}

.lp-mcp-copy {
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.lp-section-title {
  margin: 0;
  font-size: clamp(22px, 2.5vw, 28px);
  font-weight: 600;
  letter-spacing: -0.025em;
  line-height: 1.24;
  color: var(--p-text);
}

.lp-section-lead {
  margin: 10px 0 0;
  font-size: 13.5px;
  line-height: 1.72;
  color: var(--p-muted);
}

.lp-section-lead code {
  padding: 1px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 12px;
  color: var(--p-text);
}

.lp-mcp-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 24px 0 0;
}

.lp-metric-cell {
  padding: 14px 14px 15px;
  border-radius: 14px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 10px 24px var(--p-shadow);
}

.lp-metric-value {
  font-family: var(--p-mono);
  font-variant-numeric: tabular-nums;
  font-size: 24px;
  font-weight: 700;
  letter-spacing: -0.03em;
  line-height: 1.15;
}

.lp-metric-unit {
  margin: 5px 0 0;
  font-family: var(--p-mono);
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--p-text);
}

.lp-metric-desc {
  margin: 4px 0 0;
  font-size: 11.5px;
  line-height: 1.45;
  color: var(--p-muted);
}

.lp-mcp-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 24px;
}

/* Right Column: Brushed Metal-Framed macOS Terminal */
.lp-mcp-terminal-wrap {
  padding: 10px;
  border-radius: 18px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 20px 48px var(--p-shadow);
}

.lp-terminal {
  width: 100%;
  border-radius: 12px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  overflow: hidden;
}

.lp-terminal-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-bottom: 1px solid var(--p-line);
  background: color-mix(in srgb, var(--p-bg) 70%, var(--p-surface));
}

.lp-terminal-lights {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex: none;
}

.lp-terminal-lights span {
  width: 9px;
  height: 9px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-glass-hover);
}

.lp-code-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  min-width: 0;
}

.lp-code-tab {
  padding: 4px 9px;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--p-muted);
  font-size: 11.5px;
  font-weight: 550;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}

.lp-code-tab:hover {
  color: var(--p-text);
  background: var(--p-glass-hover);
}

.lp-code-tab.is-active {
  background: var(--p-surface-elevated);
  border-color: var(--p-line-strong);
  color: var(--p-text);
  box-shadow: var(--p-inset);
}

.lp-terminal-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 14px;
  border-bottom: 1px solid var(--p-line);
  background: var(--p-glass);
}

.lp-copy-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  color: var(--p-text);
  font-size: 11.5px;
  font-weight: 550;
  cursor: pointer;
  box-shadow: var(--p-inset);
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.lp-copy-btn:hover {
  border-color: var(--p-faint);
  background: var(--p-glass-hover);
}

.lp-code-pre {
  margin: 0;
  padding: 20px 18px;
  overflow-x: auto;
  font-family: var(--p-mono);
  font-size: 12px;
  line-height: 1.7;
  color: var(--p-text);
  background: var(--p-surface);
  min-height: 184px;
}

/* ============================================================================
   03 / DESKTOP UTILITY BAR + 4 CNC MACHINED METAL SECURITY CARDS
   ============================================================================ */
.lp-desktop-bar {
  scroll-margin-top: 84px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px 20px;
  padding: 16px 22px;
  border-radius: 16px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 12px 28px var(--p-shadow);
}

.lp-desktop-bar-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.lp-desktop-badge {
  font-family: var(--p-mono);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: var(--p-text);
}

.lp-desktop-note {
  font-size: 12.5px;
  color: var(--p-muted);
}

.lp-desktop-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.lp-desktop-btn {
  min-height: 34px;
  padding: 0 13px;
  font-size: 12px;
}

.lp-sec-band {
  scroll-margin-top: 84px;
  margin-top: 32px;
}

.lp-sec-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px 20px;
  margin-bottom: 20px;
}

.lp-sec-heading {
  margin: 0;
  font-size: clamp(20px, 2.2vw, 24px);
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--p-text);
}

.lp-sec-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.lp-sec-card {
  position: relative;
  isolation: isolate;
  padding: 22px 20px 24px;
  border-radius: 16px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 14px 32px var(--p-shadow);
  overflow: hidden;
  transition:
    transform 0.3s cubic-bezier(0.22, 1, 0.36, 1),
    border-color 0.25s ease,
    box-shadow 0.3s ease;
}

.lp-sec-card::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  border-radius: inherit;
  pointer-events: none;
  background: radial-gradient(
    240px circle at var(--spot-x, 50%) var(--spot-y, 0%),
    var(--p-rim-light),
    transparent 68%
  );
  opacity: 0;
  transition: opacity 0.3s ease;
}

@media (hover: hover) {
  .lp-sec-card:hover {
    transform: translateY(-3px);
    border-color: color-mix(in srgb, var(--p-line-strong) 70%, var(--p-text));
    box-shadow: var(--p-inset), 0 18px 38px var(--p-shadow);
  }
  .lp-sec-card:hover::before {
    opacity: 1;
  }
}

.lp-sec-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 14px;
}

.lp-sec-code {
  font-family: var(--p-mono);
  font-variant-numeric: tabular-nums;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--p-muted);
}

.lp-sec-dot {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: var(--p-status-ok);
  box-shadow: 0 0 8px color-mix(in srgb, var(--p-status-ok) 65%, transparent);
  flex: none;
}

.lp-sec-card h3 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--p-text);
}

.lp-sec-card p {
  margin: 8px 0 0;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--p-muted);
}

/* ============================================================================
   CLOSING MACHINED METAL HERO PLAQUE
   ============================================================================ */
.lp-closing-wrap {
  padding-bottom: 72px;
  content-visibility: auto;
  contain-intrinsic-size: auto 280px;
}

.lp-closing-plaque {
  position: relative;
  overflow: hidden;
  padding: clamp(48px, 6.5vw, 76px) 32px;
  border-radius: 20px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-brushed), var(--p-material);
  box-shadow: var(--p-inset), 0 22px 54px var(--p-shadow);
  text-align: center;
}

.lp-finale-glow {
  position: absolute;
  top: -120px;
  left: 50%;
  transform: translateX(-50%);
  width: min(680px, 90%);
  height: 220px;
  pointer-events: none;
  background: radial-gradient(
    ellipse 64% 56% at 50% 45%,
    color-mix(in srgb, var(--p-text) 8%, transparent),
    transparent 74%
  );
}

.lp-finale-inner {
  position: relative;
  z-index: 1;
  max-width: 560px;
  margin-inline: auto;
}

.lp-finale-title {
  margin: 12px 0 0;
  font-size: clamp(24px, 3.2vw, 34px);
  font-weight: 650;
  letter-spacing: -0.03em;
  line-height: 1.2;
  color: var(--p-text);
}

.lp-finale-actions {
  display: flex;
  justify-content: center;
  margin-top: 26px;
}

/* ============================================================================
   RESPONSIVE BREAKPOINTS
   ============================================================================ */
@media (max-width: 980px) {
  .lp-mcp-split {
    grid-template-columns: minmax(0, 1fr);
    gap: 24px;
  }

  .lp-sec-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .lp-tray-shell {
    padding: 6px;
    border-radius: 14px;
  }

  .lp-mcp-metrics {
    grid-template-columns: minmax(0, 1fr);
  }

  .lp-desktop-bar {
    padding: 16px 18px;
  }

  .lp-sec-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .lp-closing-plaque {
    padding: 44px 20px;
  }
}
</style>
