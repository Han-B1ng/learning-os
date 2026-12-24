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
import { usePortalTheme } from '@/modules/portal/composables/usePortalTheme'
import { useScrollReveal } from '@/modules/portal/composables/useScrollReveal'
import { moveSpotlight } from '@/modules/portal/composables/useSpotlight'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const root = ref<HTMLElement>()
const session = useOwnerSessionStore()
const { portalTheme } = usePortalTheme()
const motionIdle = useMotionBudget(root)
useScrollReveal(root)

const isUnlocked = computed(() => session.phase === 'unlocked')
const currentOrigin = computed(() =>
  typeof window !== 'undefined' && window.location?.origin
    ? window.location.origin
    : 'https://learning.example.com',
)

const topbarLinks = [
  { label: '工作台', href: '#stage' },
  { label: '核心能力', href: '#capabilities' },
  { label: 'AI & MCP', href: '#ai-mcp' },
  { label: '桌面端', href: '#desktop-download' },
  { label: '安全架构', href: '#security' },
  { label: '开发者文档', to: '/docs' },
]

const DESKTOP_RELEASE_URL = 'https://github.com/Han-B1ng/learning-os/releases/latest'

const mcpMetrics = [
  { value: '31', unit: 'Scoped Tools', desc: '最小权限令牌绑定工作区' },
  { value: '< 50ms', unit: 'SSE Sync', desc: 'AI 写入实时回推工作台' },
  { value: '0', unit: 'Bridge Required', desc: '原生 Streamable HTTP 直连' },
] as const

const securityBaseline = [
  {
    index: '01',
    code: 'JWT Rotation',
    title: '多用户 JWT + 可吊销会话',
    detail: 'HS256 Access JWT 与数据库持久化 Refresh Rotation，重放即触发整族熔断，Web 与桌面端双通道隔离。',
  },
  {
    index: '02',
    code: '0ms Eviction',
    title: '即时踢下线与缓存驱逐',
    detail: '登出、踢设备、改密或停用账号即刻驱逐后端热缓存、清空本地快照并断开 SSE 长连接。',
  },
  {
    index: '03',
    code: 'Modulith Isolation',
    title: '模块边界与租户强隔离',
    detail: 'Spring Boot 3.4 十大业务模块包边界受架构单测守护，PostgreSQL 复合外键防跨空间关联。',
  },
  {
    index: '04',
    code: 'AES-256-GCM',
    title: '凭据加密与出站白名单',
    detail: '外部集成凭据采用随机 IV 加密落库，所有出站请求严格校验 HTTPS 与目标域名白名单。',
  },
] as const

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
      <!-- ACT 1: CINEMATIC HERO + HORIZON-BLENDED 1:1 INTERACTIVE WORKBENCH -->
      <section id="stage" class="portal-layout lp-hero">
        <div class="lp-hero-head">
          <a href="#capabilities" class="lp-release-pill">
            <span class="lp-release-dot" aria-hidden="true" />
            <span>V3.7 · 艾宾浩斯温习 · Obsidian 导入 · 桌面端 3.7</span>
            <span class="lp-release-arrow" aria-hidden="true">→</span>
          </a>

          <h1 class="lp-hero-title">
            把每一次灵光乍现，<br />
            沉淀为清晰可控的知识体系
          </h1>

          <p class="lp-hero-desc">
            面向长期学习者与 AI 伴学时代的个人学习操作系统。将秒级收件箱捕获、无限层级知识树、周期推进、费曼复述与 Claude Code / Cursor 原生 MCP 融为一体。
          </p>

          <div class="lp-hero-ctas">
            <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary portal-btn-lg">
              进入工作台 <ArrowRight class="size-4" />
            </RouterLink>
            <template v-else>
              <RouterLink to="/register" class="portal-btn-primary portal-btn-lg">
                <UserPlus class="size-4" /> 凭邀请码注册
              </RouterLink>
              <RouterLink to="/login" class="portal-btn-secondary portal-btn-lg">
                <KeyRound class="size-4" /> 账号登录
              </RouterLink>
            </template>
            <RouterLink to="/docs" class="portal-btn-ghost portal-btn-lg">
              <BookOpen class="size-4" /> 开发者文档 →
            </RouterLink>
          </div>
        </div>

        <!-- Horizon Spotlight Blend for the 1:1 Workbench Showcase -->
        <div class="lp-horizon-stage">
          <div class="lp-horizon-halo" aria-hidden="true" />
          <div class="lp-horizon-specular" aria-hidden="true" />
          <div class="lp-horizon-body">
            <PortalWorkbenchShowcase />
          </div>
          <div class="lp-horizon-fade" aria-hidden="true" />
        </div>
      </section>

      <!-- UNIFIED 1PX HAIRLINE ARCHITECTURAL FRAME FOR ACTS 2–5 -->
      <div class="portal-arch-frame">
        <!-- ACT 2: THE NEW LEARNING OS (SEAMLESS 2×3 OPTICAL 3D GRID) -->
        <section id="capabilities" class="portal-arch-band lp-arch-section" data-reveal>
          <PortalFeatureBento3D :is-unlocked="isUnlocked" />
        </section>

        <!-- ACT 3: AI NATIVE MCP & OPENAPI TERMINAL STAGE -->
        <section id="ai-mcp" class="portal-arch-band lp-arch-section" data-reveal>
          <div class="lp-mcp-split">
            <div class="lp-mcp-copy">
              <span class="portal-micro">AI NATIVE MCP &amp; OPENAPI</span>
              <h2 class="lp-section-title">一行配置，把知识库接入任意 AI 助手</h2>
              <p class="lp-section-lead">
                在工作台 <code>/settings/ai-connections</code> 签发绑定工作区与最小权限的
                <code>los_mcp_*</code> 令牌，无需部署中转桥接即可直接接入 Claude Code、Cursor 或 Codex。
              </p>

              <dl class="lp-mcp-metrics">
                <div v-for="metric in mcpMetrics" :key="metric.unit" class="lp-metric-cell">
                  <dt class="lp-metric-value">{{ metric.value }}</dt>
                  <dd class="lp-metric-unit">{{ metric.unit }}</dd>
                  <dd class="lp-metric-desc">{{ metric.desc }}</dd>
                </div>
              </dl>

              <div class="lp-mcp-actions">
                <RouterLink to="/docs/mcp" class="portal-btn-primary">
                  <Terminal class="size-4" /> MCP 接入文档
                </RouterLink>
                <RouterLink to="/docs/api" class="portal-btn-secondary">
                  浏览 OpenAPI 字典
                </RouterLink>
              </div>
            </div>

            <div class="lp-mcp-terminal-wrap">
              <div class="lp-terminal">
                <div class="lp-terminal-bar">
                  <div class="lp-terminal-lights" aria-hidden="true">
                    <span /><span /><span />
                  </div>
                  <div class="lp-code-tabs" role="tablist" aria-label="MCP 客户端配置切换">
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
                    <span>{{ copiedMcp ? '已复制' : '复制配置' }}</span>
                  </button>
                </div>

                <pre class="lp-code-pre"><code>{{ mcpSnippet }}</code></pre>
              </div>
            </div>
          </div>
        </section>

        <!-- ACT 4: UNIFIED ARCHITECTURAL MATRIX (DESKTOP BAR + ZERO-TRUST BASELINE) -->
        <div class="portal-arch-band lp-arch-matrix" data-reveal>
          <!-- Top Band: Desktop Quick Capture & Installers -->
          <section id="desktop-download" class="lp-desktop-bar">
            <div class="lp-desktop-lead">
              <span class="portal-micro">TAURI V2 · NATIVE DESKTOP CLIENT</span>
              <h2 class="lp-desktop-title">轻量桌面客户端，随时全局秒级捕获</h2>
              <div class="lp-keycaps" aria-label="桌面端核心快捷键">
                <span class="lp-keycap-group">
                  <kbd class="lp-kbd">⌘⇧Space</kbd>
                  <span class="lp-keycap-label">Quick Capture</span>
                </span>
                <span class="lp-keycap-sep" aria-hidden="true" />
                <span class="lp-keycap-group">
                  <kbd class="lp-kbd">⌘K</kbd>
                  <span class="lp-keycap-label">Global Search</span>
                </span>
              </div>
            </div>

            <div class="lp-desktop-actions">
              <a
                :href="DESKTOP_RELEASE_URL"
                target="_blank"
                rel="noopener noreferrer"
                class="portal-btn-primary"
              >
                <Download class="size-4" /> macOS (.dmg)
              </a>
              <a
                :href="DESKTOP_RELEASE_URL"
                target="_blank"
                rel="noopener noreferrer"
                class="portal-btn-secondary"
              >
                <Monitor class="size-4" /> Windows (.msi / .exe)
              </a>
            </div>
          </section>

          <!-- Bottom Band: 4-Column Hairline-Divided Zero-Trust Engineering Baseline -->
          <section id="security" class="lp-sec-band">
            <div class="lp-sec-head">
              <div>
                <span class="portal-micro">ZERO-TRUST ENGINEERING BASELINE</span>
                <h2 class="lp-sec-heading">面向多用户与自托管的工程安全基线</h2>
              </div>
              <span class="portal-micro">SPRING BOOT 3.4 · POSTGRESQL 16</span>
            </div>

            <div class="lp-sec-grid">
              <article
                v-for="item in securityBaseline"
                :key="item.index"
                class="lp-sec-cell"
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
          </section>
        </div>

        <!-- ACT 5: MINIMALIST EDITORIAL CLOSING CTA -->
        <section class="portal-arch-band lp-finale" data-reveal>
          <div class="lp-finale-glow" aria-hidden="true" />
          <div class="lp-finale-inner">
            <span class="portal-micro">INVITE ONLY · READY IN SECONDS</span>
            <h2 class="lp-finale-title">开始构建你的长期学习操作系统</h2>
            <p class="lp-finale-desc">
              凭邀请码即时初始化专属知识空间，或先查阅开放的 MCP 工具规范与私有化部署指南。
            </p>
            <div class="lp-finale-actions">
              <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary portal-btn-lg">
                进入工作台 <ArrowRight class="size-4" />
              </RouterLink>
              <RouterLink v-else to="/register" class="portal-btn-primary portal-btn-lg">
                <UserPlus class="size-4" /> 凭邀请码注册
              </RouterLink>
              <RouterLink to="/docs" class="portal-btn-secondary portal-btn-lg">
                <BookOpen class="size-4" /> 探索开发者文档
              </RouterLink>
            </div>
          </div>
        </section>
      </div>
    </main>

    <PortalFooter />
  </div>
</template>

<style scoped>
.lp-main {
  flex: 1;
}

/* ============================================================================
   ACT 1: CINEMATIC HERO & HORIZON-BLENDED WORKBENCH STAGE
   ============================================================================ */
.lp-hero {
  padding-block: clamp(36px, 5.5vw, 68px) 32px;
}

.lp-hero-head {
  max-width: 740px;
  margin-inline: auto;
  text-align: center;
}

.lp-release-pill {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-glass);
  color: var(--p-muted);
  font-size: 12px;
  font-weight: 500;
  letter-spacing: -0.005em;
  text-decoration: none;
  box-shadow: var(--p-inset);
  transition: border-color 0.2s ease, background-color 0.2s ease, color 0.2s ease;
}

.lp-release-pill:hover {
  border-color: var(--p-faint);
  background: var(--p-glass-hover);
  color: var(--p-text);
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
  line-height: 1.12;
  font-weight: 680;
  letter-spacing: -0.035em;
  background: var(--p-metal);
  background-clip: text;
  -webkit-background-clip: text;
  color: transparent;
}

.lp-hero-desc {
  margin: 18px auto 0;
  max-width: 54ch;
  font-size: 14.5px;
  line-height: 1.72;
  color: var(--p-muted);
}

.lp-hero-ctas {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 28px;
}

/* Horizon Spotlight Blend around PortalWorkbenchShowcase */
.lp-horizon-stage {
  position: relative;
  margin-top: 44px;
  padding-top: 18px;
}

.lp-horizon-halo {
  position: absolute;
  left: 50%;
  top: -36px;
  transform: translateX(-50%);
  width: min(880px, 92%);
  height: 180px;
  pointer-events: none;
  z-index: 0;
  background: radial-gradient(
    ellipse 70% 60% at 50% 42%,
    color-mix(in srgb, var(--p-text) 9%, transparent),
    transparent 72%
  );
  filter: blur(18px);
}

.lp-horizon-specular {
  position: relative;
  z-index: 2;
  width: min(760px, 84%);
  height: 1px;
  margin: 0 auto 22px;
  background: linear-gradient(
    90deg,
    transparent 0%,
    var(--p-line) 18%,
    var(--p-line-strong) 50%,
    var(--p-line) 82%,
    transparent 100%
  );
}

.lp-horizon-body {
  position: relative;
  z-index: 2;
}

.lp-horizon-fade {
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
   ACT 3: AI NATIVE MCP & OPENAPI 2-COLUMN HAIRLINE SPLIT
   ============================================================================ */
.lp-arch-section {
  scroll-margin-top: 84px;
}

.lp-mcp-split {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.05fr);
  align-items: stretch;
}

.lp-mcp-copy {
  padding: 40px 32px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.lp-section-title {
  margin: 10px 0 0;
  font-size: clamp(21px, 2.4vw, 27px);
  font-weight: 620;
  letter-spacing: -0.025em;
  line-height: 1.25;
  color: var(--p-text);
}

.lp-section-lead {
  margin: 12px 0 0;
  font-size: 13.5px;
  line-height: 1.72;
  color: var(--p-muted);
}

.lp-section-lead code {
  padding: 1px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 12px;
  color: var(--p-text);
}

.lp-mcp-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 26px 0 0;
  border-top: 1px solid var(--p-line);
  border-bottom: 1px solid var(--p-line);
}

.lp-metric-cell {
  padding: 16px 12px 16px 0;
}

.lp-metric-cell + .lp-metric-cell {
  padding-left: 14px;
  border-left: 1px solid var(--p-line);
}

.lp-metric-value {
  font-family: var(--p-mono);
  font-variant-numeric: tabular-nums;
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--p-text);
}

.lp-metric-unit {
  margin: 3px 0 0;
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
  margin-top: 26px;
}

/* Right Column: Refined macOS Terminal Stage */
.lp-mcp-terminal-wrap {
  border-left: 1px solid var(--p-line);
  padding: 28px;
  display: flex;
  align-items: center;
  background: color-mix(in srgb, var(--p-surface) 45%, var(--p-bg));
}

.lp-terminal {
  width: 100%;
  border-radius: 12px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  box-shadow: var(--p-inset), 0 18px 42px var(--p-shadow);
  overflow: hidden;
}

.lp-terminal-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-bottom: 1px solid var(--p-line);
  background: color-mix(in srgb, var(--p-bg) 72%, var(--p-surface));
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
  background: var(--p-surface);
  color: var(--p-text);
  font-size: 11.5px;
  font-weight: 550;
  cursor: pointer;
  transition: background-color 0.15s ease, border-color 0.15s ease;
}

.lp-copy-btn:hover {
  border-color: var(--p-faint);
  background: var(--p-surface-elevated);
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
   ACT 4: UNIFIED ARCHITECTURAL MATRIX (DESKTOP BAR + 4-COL SECURITY BASELINE)
   ============================================================================ */
.lp-desktop-bar {
  scroll-margin-top: 84px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 30px 32px;
  border-bottom: 1px solid var(--p-line);
}

.lp-desktop-lead {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.lp-desktop-title {
  margin: 0;
  font-size: clamp(18px, 2vw, 22px);
  font-weight: 620;
  letter-spacing: -0.02em;
  color: var(--p-text);
}

.lp-keycaps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 4px;
}

.lp-keycap-group {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}

.lp-kbd {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 3px 8px;
  border-radius: 6px;
  border: 1px solid var(--p-line-strong);
  background: linear-gradient(180deg, var(--p-surface-elevated), var(--p-surface));
  box-shadow: var(--p-inset), 0 1px 0 var(--p-line-strong);
  font-family: var(--p-mono);
  font-size: 11px;
  font-weight: 600;
  color: var(--p-text);
}

.lp-keycap-label {
  font-size: 12px;
  color: var(--p-muted);
}

.lp-keycap-sep {
  width: 1px;
  height: 14px;
  background: var(--p-line);
}

.lp-desktop-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

/* Security Baseline 4-Column Hairline Grid */
.lp-sec-band {
  scroll-margin-top: 84px;
}

.lp-sec-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  padding: 28px 32px 22px;
  border-bottom: 1px solid var(--p-line);
}

.lp-sec-heading {
  margin: 6px 0 0;
  font-size: clamp(18px, 2vw, 22px);
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--p-text);
}

.lp-sec-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.lp-sec-cell {
  position: relative;
  isolation: isolate;
  padding: 26px 24px 30px;
  overflow: hidden;
  transition: background-color 0.25s ease;
}

.lp-sec-cell + .lp-sec-cell {
  border-left: 1px solid var(--p-line);
}

.lp-sec-cell::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  pointer-events: none;
  background: radial-gradient(
    240px circle at var(--spot-x, 50%) var(--spot-y, 0%),
    color-mix(in srgb, var(--p-text) 5%, transparent),
    transparent 68%
  );
  opacity: 0;
  transition: opacity 0.3s ease;
}

@media (hover: hover) {
  .lp-sec-cell:hover::before {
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

.lp-sec-cell h3 {
  margin: 0;
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: var(--p-text);
}

.lp-sec-cell p {
  margin: 8px 0 0;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--p-muted);
}

/* ============================================================================
   ACT 5: MINIMALIST EDITORIAL CLOSING CTA
   ============================================================================ */
.lp-finale {
  position: relative;
  overflow: hidden;
  padding: clamp(56px, 8vw, 96px) 32px;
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
    ellipse 68% 58% at 50% 45%,
    color-mix(in srgb, var(--p-text) 8%, transparent),
    transparent 72%
  );
  filter: blur(22px);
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

.lp-finale-desc {
  margin: 12px auto 0;
  font-size: 14px;
  line-height: 1.7;
  color: var(--p-muted);
}

.lp-finale-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 26px;
}

/* ============================================================================
   RESPONSIVE BREAKPOINTS
   ============================================================================ */
@media (max-width: 980px) {
  .lp-mcp-split {
    grid-template-columns: minmax(0, 1fr);
  }

  .lp-mcp-terminal-wrap {
    border-left: 0;
    border-top: 1px solid var(--p-line);
    padding: 24px 20px;
  }

  .lp-mcp-copy {
    padding: 32px 24px;
  }

  .lp-sec-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .lp-sec-cell:nth-child(3) {
    border-left: 0;
  }

  .lp-sec-cell:nth-child(n + 3) {
    border-top: 1px solid var(--p-line);
  }
}

@media (max-width: 640px) {
  .lp-mcp-metrics {
    grid-template-columns: minmax(0, 1fr);
  }

  .lp-metric-cell,
  .lp-metric-cell + .lp-metric-cell {
    padding: 12px 0;
    border-left: 0;
  }

  .lp-metric-cell + .lp-metric-cell {
    border-top: 1px solid var(--p-line);
  }

  .lp-desktop-bar,
  .lp-sec-head {
    padding: 22px 18px;
  }

  .lp-sec-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .lp-sec-cell + .lp-sec-cell {
    border-left: 0;
    border-top: 1px solid var(--p-line);
  }

  .lp-sec-cell {
    padding: 22px 18px;
  }

  .lp-finale {
    padding: 48px 18px;
  }
}
</style>
