<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowRight,
  BookOpen,
  CalendarRange,
  Check,
  Copy,
  Cpu,
  Download,
  FolderTree,
  Inbox,
  KeyRound,
  Monitor,
  Network,
  ShieldCheck,
  Terminal,
  UserPlus,
} from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import '@/modules/portal/portal.css'
import ChapterHeading from '@/modules/portal/components/ChapterHeading.vue'
import PortalFooter from '@/modules/portal/components/PortalFooter.vue'
import PortalTopBar from '@/modules/portal/components/PortalTopBar.vue'
import PortalWorkbenchShowcase from '@/modules/portal/components/PortalWorkbenchShowcase.vue'
import StatusBadge from '@/modules/portal/components/StatusBadge.vue'
import { useMotionBudget } from '@/modules/portal/composables/useMotionBudget'
import { usePortalTheme } from '@/modules/portal/composables/usePortalTheme'
import { moveSpotlight } from '@/modules/portal/composables/useSpotlight'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const root = ref<HTMLElement>()
const session = useOwnerSessionStore()
const { portalTheme } = usePortalTheme()
const motionIdle = useMotionBudget(root)

const isUnlocked = computed(() => session.phase === 'unlocked')
const currentOrigin = computed(() =>
  typeof window !== 'undefined' && window.location?.origin
    ? window.location.origin
    : 'https://learning.example.com',
)

const topbarLinks = [
  { label: '交互舞台', href: '#stage' },
  { label: '核心能力', href: '#capabilities' },
  { label: '桌面端下载', href: '#desktop-download' },
  { label: 'AI & MCP', href: '#ai-mcp' },
  { label: '安全架构', href: '#security' },
  { label: '开发者文档', to: '/docs' },
]

const DESKTOP_RELEASE_URL = 'https://github.com/Han-B1ng/learning-os/releases/latest'

const securityHighlights = [
  {
    index: '01',
    label: '多用户 JWT + 可吊销会话',
    detail: 'HS256 Access JWT + 数据库持久化 Refresh Rotation 与重放整族熔断，Web 与桌面端双通道隔离。',
  },
  {
    index: '02',
    label: '0ms 即时踢下线与缓存驱逐',
    detail: '登出、踢设备、改密、停用账号立即驱逐后端热缓存、清空本地快照并断开 SSE 长连接。',
  },
  {
    index: '03',
    label: 'Modulith 边界与租户隔离',
    detail: 'Spring Boot 3.4 十大业务模块包边界受架构单测守护，PostgreSQL 复合外键防跨空间关联。',
  },
  {
    index: '04',
    label: 'AES-256-GCM 凭据加密',
    detail: 'Notion 等外部集成凭据随机 IV 加密落库，出站请求严格校验 HTTPS 与域名白名单。',
  },
]

type McpClientTab = 'claude' | 'cursor' | 'http'

const mcpClientTabs: Array<{ id: McpClientTab; label: string; meta: string }> = [
  { id: 'claude', label: 'Claude Code CLI', meta: 'BASH · CLAUDE CLI' },
  { id: 'cursor', label: 'Cursor & Windsurf (mcp.json)', meta: 'MCP.JSON · AUTO ORIGIN' },
  { id: 'http', label: 'Codex & HTTP JSON-RPC', meta: 'STREAMABLE HTTP · CURL' },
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
      <!-- HERO & INTERACTIVE 1:1 WORKBENCH STAGE -->
      <section id="stage" class="portal-layout lp-hero">
        <div class="lp-hero-head">
          <StatusBadge label="V3.7 · 艾宾浩斯智能温习 · 团队协作 RBAC · 31 MCP 工具 · 双平台桌面端" tone="ok" />
          <h1 class="lp-hero-title">
            把每一次灵光乍现，<br />
            沉淀为<span class="portal-mark">清晰可控的知识体系</span>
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
              <BookOpen class="size-4" /> 开发者文档
            </RouterLink>
          </div>
        </div>

        <PortalWorkbenchShowcase />
      </section>

      <!-- CHAPTER 01: CORE CAPABILITIES BENTO -->
      <section id="capabilities" class="portal-layout portal-chapter">
        <ChapterHeading index="01" label="CAPTURE · GRAPH · CYCLES · REVIEW" title="克制、高密度的四大深度学习闭环">
          <span class="portal-micro">ZERO BLOAT · FULL OWNERSHIP</span>
        </ChapterHeading>

        <div class="lp-bento-grid">
          <article class="portal-card lp-bento-card lp-col-7" @pointermove="moveSpotlight">
            <div class="lp-bento-top">
              <span class="lp-bento-icon"><Inbox class="size-4" /></span>
              <span class="portal-micro">01 / QUICK CAPTURE</span>
            </div>
            <h3>秒级捕获，随时接住阅读与编码中的灵光</h3>
            <p>
              浏览器按 <code>C</code> 键，或在 Tauri 桌面端任意界面呼出全局悬浮输入框，零切换成本入箱，稍后再统一归位。
            </p>
            <div class="lp-visual-capture" aria-hidden="true">
              <div class="lp-kbd-row">
                <kbd class="lp-kbd">⌘</kbd>
                <kbd class="lp-kbd">⇧</kbd>
                <kbd class="lp-kbd lp-kbd-space">Space</kbd>
                <span class="portal-micro">GLOBAL OVERLAY</span>
              </div>
              <div class="lp-capture-box">
                <span class="lp-dot" style="background: var(--p-status-ok)" />
                <span class="truncate">整理 Raft §5.4 领导人完备性反证法推导</span>
                <span class="lp-capture-enter">↵ 入箱</span>
              </div>
            </div>
          </article>

          <article class="portal-card lp-bento-card lp-col-5" @pointermove="moveSpotlight">
            <div class="lp-bento-top">
              <span class="lp-bento-icon"><FolderTree class="size-4" /></span>
              <span class="portal-micro">02 / KNOWLEDGE TREE</span>
            </div>
            <h3>五色状态呼吸灯聚合</h3>
            <p>无限层级学科板块，子任务推进自动向上点亮父节点状态灯，兼顾局部深入与全局视野。</p>
            <div class="lp-visual-tree" aria-hidden="true">
              <div class="lp-vtree-row">
                <span class="lp-dot" style="background: var(--p-status-info)" />
                <span class="font-medium">分布式系统</span>
                <span class="ml-auto portal-micro" style="color: var(--p-status-info)">IN PROGRESS</span>
              </div>
              <div class="lp-vtree-row lp-vtree-indent">
                <span class="lp-dot" style="background: var(--p-status-warn)" />
                <span>共识协议 · Raft</span>
                <span class="ml-auto portal-micro" style="color: var(--p-status-warn)">REVIEW</span>
              </div>
              <div class="lp-vtree-row lp-vtree-indent">
                <span class="lp-dot" style="background: var(--p-status-ok)" />
                <span>网络协议 · TCP</span>
                <span class="ml-auto portal-micro" style="color: var(--p-status-ok)">DONE</span>
              </div>
            </div>
          </article>

          <article class="portal-card lp-bento-card lp-col-5" @pointermove="moveSpotlight">
            <div class="lp-bento-top">
              <span class="lp-bento-icon"><CalendarRange class="size-4" /></span>
              <span class="portal-micro">03 / FEYNMAN REVIEW</span>
            </div>
            <h3>独立复述检验，追踪真实掌握度</h3>
            <p>用自己的话写下核心推演，独立标记 Solid / Fuzzy / Revisit 并排期下次温习，绝不污染任务完成态。</p>
            <div class="lp-visual-mastery" aria-hidden="true">
              <div class="lp-mastery-bar">
                <span style="width: 56%; background: var(--p-status-ok)" />
                <span style="width: 28%; background: var(--p-status-warn)" />
                <span style="width: 16%; background: var(--p-status-purple)" />
              </div>
              <div class="lp-mastery-legend">
                <span><i style="background: var(--p-status-ok)" /> Solid 56%</span>
                <span><i style="background: var(--p-status-warn)" /> Fuzzy 28%</span>
                <span><i style="background: var(--p-status-purple)" /> Revisit 16%</span>
              </div>
            </div>
          </article>

          <article class="portal-card lp-bento-card lp-col-7" @pointermove="moveSpotlight">
            <div class="lp-bento-top">
              <span class="lp-bento-icon"><Cpu class="size-4" /></span>
              <span class="portal-micro">04 / AI NATIVE MCP</span>
            </div>
            <h3>与 Claude Code / Cursor 双向协作，实时同步</h3>
            <p>写代码或读论文时直接让 AI Agent 检索知识树、写入费曼复述或创建待办，工作台经 SSE 实时自动刷新。</p>
            <div class="lp-visual-mcp" aria-hidden="true">
              <div class="lp-mcp-node">
                <Terminal class="size-4" />
                <span>Claude Code / Cursor</span>
              </div>
              <div class="lp-mcp-wire">
                <span class="portal-micro">/mcp · JSON-RPC &amp; SSE</span>
                <div class="lp-mcp-track"><span class="lp-mcp-pulse" /></div>
              </div>
              <div class="lp-mcp-node">
                <Network class="size-4" style="color: var(--p-status-ok)" />
                <span>Learning OS</span>
              </div>
            </div>
          </article>
        </div>
      </section>

      <!-- CHAPTER 02: AI & MCP STAGE -->
      <section id="ai-mcp" class="portal-layout portal-chapter">
        <ChapterHeading index="02" label="AI NATIVE MCP & OPENAPI" title="一行配置，把知识库接入任意 AI 助手">
          <RouterLink to="/docs/mcp" class="portal-btn-ghost">查看完整接入指南 →</RouterLink>
        </ChapterHeading>

        <div class="lp-mcp-grid">
          <div class="portal-panel lp-mcp-copy">
            <span class="portal-micro">STREAMABLE HTTP · 31 SCOPED TOOLS + SKILL.MD</span>
            <h3>最小权限令牌 + SSE 毫秒级同步</h3>
            <p>
              在工作台 <code>/settings/ai-connections</code> 签发绑定工作区与最小权限的
              <code>los_mcp_*</code> 令牌，无需部署任何中转桥接即可直接接入 Claude Code、Cursor 或 Codex。
            </p>
            <div class="lp-mcp-actions">
              <RouterLink to="/docs/mcp" class="portal-btn-primary">
                <Terminal class="size-4" /> MCP 接入文档
              </RouterLink>
              <RouterLink to="/docs/api" class="portal-btn-secondary">
                浏览 OpenAPI 字典
              </RouterLink>
            </div>
          </div>

          <div class="portal-stage-surface lp-code-stage">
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
            <div class="lp-code-head">
              <span class="portal-micro">{{ activeMcpMeta }}</span>
              <button type="button" class="portal-pill" @click="copyMcpConfig">
                <Check v-if="copiedMcp" class="size-3.5" />
                <Copy v-else class="size-3.5" />
                {{ copiedMcp ? '已复制' : '复制配置' }}
              </button>
            </div>
            <pre class="lp-code-pre"><code>{{ mcpSnippet }}</code></pre>
          </div>
        </div>
      </section>

      <!-- CHAPTER 02.5: DESKTOP CLIENT DOWNLOAD -->
      <section id="desktop-download" class="portal-layout portal-chapter">
        <ChapterHeading index="02.5" label="TAURI V2 · MACOS & WINDOWS" title="轻量桌面客户端，随时全局秒级捕获">
          <a
            :href="DESKTOP_RELEASE_URL"
            target="_blank"
            rel="noopener noreferrer"
            class="portal-btn-ghost"
          >
            GitHub Releases 最新版 →
          </a>
        </ChapterHeading>

        <div class="portal-panel lp-desktop-panel">
          <div class="lp-desktop-copy">
            <span class="portal-micro">NATIVE SHELL · ZERO LOCAL DB · REALTIME SSE</span>
            <h3>系统托盘常驻 + 全局悬浮 Quick Capture</h3>
            <p>
              基于 Tauri v2 构建的极轻量原生壳：在任意代码编辑器、PDF 或浏览器页面按下
              <code>⌘/Ctrl + Shift + Space</code> 即可呼出悬浮输入框秒级入箱，并在工作台内通过
              <code>⌘K</code> 全局全文检索知识节点、任务、费曼复盘与外部资源。
            </p>
            <div class="lp-desktop-shortcuts" aria-label="桌面端核心快捷键">
              <span class="lp-shortcut-pill">
                <kbd>⌘/Ctrl</kbd><kbd>⇧</kbd><kbd>Space</kbd> 全局 Quick Capture
              </span>
              <span class="lp-shortcut-pill">
                <kbd>⌘/Ctrl</kbd><kbd>K</kbd> 全局全文搜索
              </span>
            </div>
          </div>
          <div class="lp-desktop-actions">
            <a
              :href="DESKTOP_RELEASE_URL"
              target="_blank"
              rel="noopener noreferrer"
              class="portal-btn-primary portal-btn-lg"
            >
              <Download class="size-4" /> 下载 macOS (.dmg)
            </a>
            <a
              :href="DESKTOP_RELEASE_URL"
              target="_blank"
              rel="noopener noreferrer"
              class="portal-btn-secondary portal-btn-lg"
            >
              <Monitor class="size-4" /> 下载 Windows (.msi / .exe)
            </a>
            <span class="portal-micro">GITHUB RELEASES · DUAL-PLATFORM INSTALLERS</span>
          </div>
        </div>
      </section>

      <!-- CHAPTER 03: SECURITY & ARCHITECTURE -->
      <section id="security" class="portal-layout portal-chapter">
        <ChapterHeading index="03" label="SECURITY & MODULITH ARCHITECTURE" title="面向多用户与自托管的零信任工程基线">
          <span class="portal-micro">SPRING BOOT 3.4 · POSTGRESQL 16</span>
        </ChapterHeading>

        <div class="lp-sec-grid">
          <article
            v-for="item in securityHighlights"
            :key="item.label"
            class="portal-card lp-sec-card"
            @pointermove="moveSpotlight"
          >
            <div class="lp-sec-top">
              <ShieldCheck class="size-4" aria-hidden="true" />
              <span class="portal-micro">{{ item.index }} / VERIFIED</span>
            </div>
            <h3>{{ item.label }}</h3>
            <p>{{ item.detail }}</p>
          </article>
        </div>

        <!-- BOTTOM CTA -->
        <div class="portal-panel lp-cta-strip">
          <div>
            <span class="portal-micro">INVITE ONLY · READY IN SECONDS</span>
            <h3>准备好搭建你的长期学习操作系统了吗？</h3>
            <p>输入邀请码即可初始化专属空间，或先查阅开放的开发者接口与私有化部署文档。</p>
          </div>
          <div class="lp-cta-actions">
            <RouterLink v-if="isUnlocked" to="/" class="portal-btn-primary portal-btn-lg">
              进入工作台 <ArrowRight class="size-4" />
            </RouterLink>
            <RouterLink v-else to="/register" class="portal-btn-primary portal-btn-lg">
              <UserPlus class="size-4" /> 凭邀请码注册
            </RouterLink>
            <RouterLink to="/docs" class="portal-btn-secondary portal-btn-lg">
              <BookOpen class="size-4" /> 探索 /docs
            </RouterLink>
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

.lp-hero {
  padding-block: clamp(32px, 5vw, 56px) 64px;
}

.lp-hero-head {
  max-width: 740px;
  margin-inline: auto;
  text-align: center;
}

.lp-hero-title {
  margin-top: 20px;
  font-size: clamp(32px, 4.6vw, 52px);
  line-height: 1.15;
  font-weight: 680;
  letter-spacing: -0.035em;
  color: var(--p-text);
}

.lp-hero-desc {
  margin: 18px auto 0;
  max-width: 58ch;
  font-size: 14.5px;
  line-height: 1.75;
  color: var(--p-muted);
}

.lp-hero-ctas {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
  margin-top: 26px;
}

.lp-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

/* BENTO GRID */
.lp-bento-grid {
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  gap: 16px;
}

.lp-col-7 { grid-column: span 7; }
.lp-col-5 { grid-column: span 5; }

.lp-bento-card {
  display: flex;
  flex-direction: column;
  padding: 22px;
}

.lp-bento-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.lp-bento-icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  color: var(--p-text);
}

.lp-bento-card h3 {
  font-size: 16px;
  font-weight: 600;
  color: var(--p-text);
}

.lp-bento-card > p {
  margin-top: 7px;
  font-size: 13px;
  line-height: 1.65;
  color: var(--p-muted);
}

.lp-desktop-panel {
  display: grid;
  grid-template-columns: minmax(0, 1.4fr) minmax(0, 0.9fr);
  gap: 24px;
  align-items: center;
  padding: 26px 28px;
}

.lp-desktop-copy h3 {
  margin-top: 8px;
  font-size: 20px;
  font-weight: 620;
  color: var(--p-text);
}

.lp-desktop-copy p {
  margin-top: 10px;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--p-muted);
}

.lp-desktop-shortcuts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 16px;
}

.lp-shortcut-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 10px;
  border-radius: 8px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  font-size: 12px;
  color: var(--p-text);
}

.lp-shortcut-pill kbd {
  padding: 1px 5px;
  border-radius: 4px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 10.5px;
  color: var(--p-muted);
}

.lp-desktop-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: stretch;
}

.lp-desktop-actions > span {
  text-align: center;
  margin-top: 4px;
}

@media (max-width: 820px) {
  .lp-desktop-panel {
    grid-template-columns: minmax(0, 1fr);
    padding: 20px;
  }
}

.lp-bento-card code {
  padding: 1px 5px;
  border-radius: 4px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 11.5px;
}

.lp-visual-capture,
.lp-visual-tree,
.lp-visual-mastery,
.lp-visual-mcp {
  margin-top: auto;
  padding-top: 18px;
}

.lp-visual-capture {
  display: grid;
  gap: 10px;
}

.lp-kbd-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.lp-kbd {
  display: inline-grid;
  place-items: center;
  min-width: 28px;
  height: 28px;
  padding: 0 8px;
  border-radius: 7px;
  border: 1px solid var(--p-line-strong);
  border-bottom-width: 3px;
  background: var(--p-surface-elevated);
  font-family: var(--p-mono);
  font-size: 11px;
  font-weight: 600;
  color: var(--p-text);
}

.lp-kbd-space {
  padding-inline: 14px;
}

.lp-capture-box {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 13px;
  border-radius: 10px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  font-size: 12.5px;
}

.lp-capture-enter {
  margin-left: auto;
  padding: 2px 7px;
  border-radius: 5px;
  background: var(--p-button);
  color: var(--p-button-text);
  font-size: 10.5px;
  font-weight: 600;
  flex-shrink: 0;
}

.lp-visual-tree {
  display: grid;
  gap: 6px;
}

.lp-vtree-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-size: 12px;
}

.lp-vtree-indent {
  margin-left: 16px;
}

.lp-visual-mastery {
  display: grid;
  gap: 9px;
}

.lp-mastery-bar {
  display: flex;
  height: 9px;
  gap: 2px;
  border-radius: 999px;
  overflow: hidden;
  background: var(--p-surface);
}

.lp-mastery-bar span {
  height: 100%;
  border-radius: 999px;
}

.lp-mastery-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-family: var(--p-mono);
  font-size: 11px;
  color: var(--p-muted);
}

.lp-mastery-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.lp-mastery-legend i {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  display: inline-block;
}

.lp-visual-mcp {
  display: grid;
  grid-template-columns: auto minmax(80px, 1fr) auto;
  align-items: center;
  gap: 12px;
}

.lp-mcp-node {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 12px;
  border-radius: 9px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  font-size: 12px;
  font-weight: 550;
}

.lp-mcp-wire {
  display: grid;
  gap: 5px;
  text-align: center;
}

.lp-mcp-track {
  position: relative;
  height: 2px;
  background: var(--p-line-strong);
  overflow: hidden;
  border-radius: 999px;
}

.lp-mcp-pulse {
  position: absolute;
  inset: 0;
  width: 42%;
  background: var(--p-text);
  animation: lp-wire-pulse 2.2s ease-in-out infinite;
}

@keyframes lp-wire-pulse {
  0% { transform: translateX(-100%); }
  100% { transform: translateX(300%); }
}

/* MCP STAGE */
.lp-mcp-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 20px;
  align-items: stretch;
}

.lp-mcp-copy {
  padding: 26px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}

.lp-mcp-copy h3 {
  margin-top: 8px;
  font-size: 20px;
  font-weight: 600;
}

.lp-mcp-copy p {
  margin-top: 10px;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--p-muted);
}

.lp-mcp-copy code {
  padding: 1px 5px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 12px;
}

.lp-mcp-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 22px;
}

.lp-code-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--p-line);
  background: var(--p-bg);
}

.lp-code-tab {
  padding: 5px 10px;
  border-radius: 7px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--p-muted);
  font-size: 11.5px;
  font-weight: 560;
  cursor: pointer;
  transition: background 0.15s, color 0.15s, border-color 0.15s;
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

.lp-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  border-bottom: 1px solid var(--p-line);
  background: var(--p-glass);
}

.lp-code-pre {
  margin: 0;
  padding: 18px;
  overflow-x: auto;
  font-family: var(--p-mono);
  font-size: 12px;
  line-height: 1.65;
  color: var(--p-text);
  background: var(--p-surface);
}

/* SECURITY */
.lp-sec-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 15px;
}

.lp-sec-card {
  padding: 20px 22px;
}

.lp-sec-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  color: var(--p-muted);
}

.lp-sec-card h3 {
  font-size: 15px;
  font-weight: 600;
}

.lp-sec-card p {
  margin-top: 6px;
  font-size: 12.5px;
  line-height: 1.65;
  color: var(--p-muted);
}

.lp-cta-strip {
  margin-top: 28px;
  padding: 26px 28px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.lp-cta-strip h3 {
  margin-top: 6px;
  font-size: 19px;
  font-weight: 600;
}

.lp-cta-strip p {
  margin-top: 4px;
  font-size: 13px;
  color: var(--p-muted);
}

.lp-cta-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

@media (max-width: 980px) {
  .lp-mcp-grid,
  .lp-sec-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .lp-col-7,
  .lp-col-5 {
    grid-column: span 12;
  }
}

@media (max-width: 760px) {
  .lp-visual-mcp {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
