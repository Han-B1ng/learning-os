<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowRight,
  BookOpen,
  CalendarRange,
  Check,
  Copy,
  Cpu,
  Inbox,
  KeyRound,
  Layers,
  Lock,
  Moon,
  Network,
  ShieldCheck,
  Sparkles,
  Sun,
  Terminal,
  UserPlus,
} from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()

const isUnlocked = computed(() => session.phase === 'unlocked')
const currentOrigin = computed(() =>
  typeof window !== 'undefined' && window.location?.origin
    ? window.location.origin
    : 'https://learning.example.com',
)

const isDark = computed(() => {
  if (workbench.theme === 'dark') return true
  if (workbench.theme === 'light') return false
  return typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: dark)').matches
})

function toggleTheme() {
  workbench.setTheme(isDark.value ? 'light' : 'dark')
}

type PreviewStageId = 'inbox' | 'tree' | 'cycles' | 'feynman' | 'mcp'

interface PreviewStage {
  id: PreviewStageId
  label: string
  badge: string
  colorVar: string
  headline: string
  summary: string
  items: Array<{ code: string; title: string; meta: string; dotVar: string }>
}

const previewStages: PreviewStage[] = [
  {
    id: 'inbox',
    label: '收件箱捕获',
    badge: 'C / ⌘⇧Space',
    colorVar: 'var(--status-gray)',
    headline: '灵感 0 阻力入箱，稍后归位知识树',
    summary: 'Web 快捷键 C 或 Tauri 桌面全局悬浮窗秒级捕获，不打断阅读与编码心流。',
    items: [
      { code: 'INB-01', title: '精读 Raft 论文 §5.4 领导人完备性证明', meta: 'Inbox · 高优', dotVar: 'var(--status-gray)' },
      { code: 'INB-02', title: '整理 PostgreSQL MVCC 与 Vacuum 笔记', meta: 'Inbox · 桌面端捕获', dotVar: 'var(--status-gray)' },
      { code: 'INB-03', title: '对比 HTTP/3 QUIC 0-RTT 重放防护边界', meta: 'Inbox · 待归类', dotVar: 'var(--status-gray)' },
    ],
  },
  {
    id: 'tree',
    label: '知识树 & 图谱',
    badge: '五色状态聚合',
    colorVar: 'var(--status-blue)',
    headline: '无限层级知识板块 + 节点级工作流继承',
    summary: '树形结构与双向链接互补，子任务与全局图谱五色状态自动聚合，进度一目了然。',
    items: [
      { code: 'SYS-14', title: '分布式系统 / 共识协议', meta: '进行中 · 蓝灯', dotVar: 'var(--status-blue)' },
      { code: 'SYS-09', title: '存储引擎 / LSM-Tree 与 WAL', meta: '待复核 · 黄灯', dotVar: 'var(--status-yellow)' },
      { code: 'SYS-03', title: '网络协议 / TCP 拥塞控制', meta: '全部完成 · 绿灯', dotVar: 'var(--status-green)' },
    ],
  },
  {
    id: 'cycles',
    label: '周期 & 里程碑',
    badge: 'Cycles',
    colorVar: 'var(--status-purple)',
    headline: '按周期推进，脱离死板打卡焦虑',
    summary: '横向组织学习周期与里程碑，不改变任务主归属，未完成项支持一键顺延至下周期。',
    items: [
      { code: 'CYC-12', title: 'W48 · 数据库内核攻坚周', meta: '6 / 8 任务推进中', dotVar: 'var(--status-blue)' },
      { code: 'MLS-04', title: '完成 MIT 6.824 Lab 2B 日志复制', meta: '里程碑 · 2026-12-20', dotVar: 'var(--status-purple)' },
      { code: 'CYC-11', title: 'W47 · 编译原理词法与语法分析', meta: '已归档总结', dotVar: 'var(--status-green)' },
    ],
  },
  {
    id: 'feynman',
    label: '费曼复述',
    badge: 'Review',
    colorVar: 'var(--status-green)',
    headline: '独立复述检验真知，绝不污染完成状态',
    summary: '用 Markdown 写下自己的费曼复述，标记 Solid / Fuzzy / Revisit 并排期下次复习。',
    items: [
      { code: 'REV-21', title: '为什么 Raft 不允许直接提交前任任期的日志？', meta: 'Solid · 下次复习 +14d', dotVar: 'var(--status-green)' },
      { code: 'REV-19', title: 'B+Tree 并发 Latch Crabbing 死锁避免', meta: 'Fuzzy · 3 天后复盘', dotVar: 'var(--status-yellow)' },
      { code: 'REV-15', title: 'JWT Refresh Rotation 与重放熔断机制', meta: 'Solid · 已归档 Notion', dotVar: 'var(--status-purple)' },
    ],
  },
  {
    id: 'mcp',
    label: 'MCP 实时同步',
    badge: 'JSON-RPC + SSE',
    colorVar: 'var(--accent)',
    headline: 'AI Agent 原生协作，SSE 毫秒级同步工作台',
    summary: 'Claude Code、Cursor、Codex 通过作用域令牌直连知识库，写入后工作台自动刷新。',
    items: [
      { code: 'MCP', title: 'capture_inbox("复盘 HikariCP 保活参数")', meta: 'los_mcp_*** · 200 OK', dotVar: 'var(--status-blue)' },
      { code: 'MCP', title: 'record_learning_review(outcome="solid")', meta: 'SSE 广播已送达', dotVar: 'var(--status-green)' },
      { code: 'SSE', title: 'workspace_changed · AI 已同步更新', meta: '0 刷新实时生效', dotVar: 'var(--status-purple)' },
    ],
  },
]

const activeStageId = ref<PreviewStageId>('tree')
const activeStage = computed(
  () => previewStages.find((stage) => stage.id === activeStageId.value) ?? previewStages[0]!,
)

const capabilities = [
  {
    icon: Inbox,
    title: '秒级捕获（Inbox & Tauri 桌面端）',
    badge: 'C / ⌘⇧Space',
    description:
      '浏览器按 C 键或桌面端全局呼出悬浮捕获窗，记录灵感、论文片段与待办任务，支持一键归档整理入知识树。',
  },
  {
    icon: Network,
    title: '结构化知识树 & 双向链接图谱',
    badge: '五色状态机',
    description:
      '无限层级知识板块、节点级自定义工作流继承与反向链接，按需渲染局部/全局关系图谱，执行进度与掌握度清晰分离。',
  },
  {
    icon: CalendarRange,
    title: '周期规划（Cycles）& 费曼复述',
    badge: '长期主义',
    description:
      '以学习周期与里程碑横向推进，摆脱机械打卡；独立 Markdown 费曼复述记录沉淀真知，并按掌握程度排期复盘。',
  },
  {
    icon: Cpu,
    title: 'AI 原生架构（MCP & OpenAPI）',
    badge: 'los_mcp_*',
    description:
      '内置 Streamable HTTP MCP 服务端、细粒度作用域令牌与 SSE 实时事件流，原生接入 Claude Code / Cursor / Codex，并支持 Notion AES-256-GCM 加密归档。',
  },
]

const securityHighlights = [
  { label: '多用户 JWT + 可吊销会话', detail: 'HS256 Access JWT + 数据库持久化 Refresh Rotation 与重放整族熔断' },
  { label: '0 秒即时踢下线', detail: '登出、踢设备、改密、停用账号立即驱逐热缓存并断开 SSE 长连接' },
  { label: '应用层租户隔离', detail: '所有工作区与子实体强校验 owner_user_id，复合外键防跨空间关联' },
  { label: 'AES-256-GCM 凭据加密', detail: 'Notion 等外部集成 Token 随机 IV 加密落库，出站防 SSRF 白名单' },
]

const copiedMcp = ref(false)
const mcpSnippet = computed(() =>
  JSON.stringify(
    {
      mcpServers: {
        'learning-os': {
          url: `${currentOrigin.value}/mcp`,
          headers: {
            Authorization: 'Bearer los_mcp_your_token_here',
          },
        },
      },
    },
    null,
    2,
  ),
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
  <div class="lp-shell">
    <header class="lp-nav">
      <div class="lp-container lp-nav-inner">
        <RouterLink class="lp-brand" to="/welcome">
          <span class="lp-brand-mark" aria-hidden="true">
            <Layers class="size-4" />
          </span>
          <span class="lp-brand-name">Learning OS</span>
          <span class="lp-version-pill">V3.1</span>
        </RouterLink>

        <nav class="lp-nav-links" aria-label="主导航">
          <a href="#workflow" class="lp-nav-link">核心工作流</a>
          <a href="#ai-mcp" class="lp-nav-link">AI &amp; MCP</a>
          <a href="#security" class="lp-nav-link">安全架构</a>
          <RouterLink to="/docs" class="lp-nav-link lp-nav-link-accent">
            <BookOpen class="size-3.5" /> 开发者文档
          </RouterLink>
        </nav>

        <div class="lp-nav-actions">
          <button
            type="button"
            class="lp-icon-btn"
            :aria-label="isDark ? '切换为浅色主题' : '切换为深色主题'"
            :title="isDark ? '切换为浅色主题' : '切换为深色主题'"
            @click="toggleTheme"
          >
            <Sun v-if="isDark" class="size-4" />
            <Moon v-else class="size-4" />
          </button>

          <RouterLink v-if="isUnlocked" to="/" class="lp-btn lp-btn-primary">
            进入工作台 <ArrowRight class="size-3.5" />
          </RouterLink>
          <template v-else>
            <RouterLink to="/login" class="lp-btn lp-btn-ghost">登录</RouterLink>
            <RouterLink to="/register" class="lp-btn lp-btn-primary">凭邀请码注册</RouterLink>
          </template>
        </div>
      </div>
    </header>

    <main>
      <section class="lp-hero">
        <div class="lp-container lp-hero-grid">
          <div class="lp-hero-copy">
            <div class="lp-eyebrow">
              <Sparkles class="size-3.5" />
              <span>面向长期学习者与 AI Agent 时代的个人学习操作系统</span>
            </div>
            <h1 class="lp-hero-title">
              把碎片灵感、结构化知识与费曼复述，<br />
              收束进一套<span class="lp-gradient-text">零延迟工作台</span>
            </h1>
            <p class="lp-hero-desc">
              Learning OS 将秒级收件箱捕获、无限层级知识树、周期里程碑执行、独立费曼复述检验与原生 MCP
              接口融为一体——让你和你的 AI Agent 在同一份长期知识库上高效协作。
            </p>

            <div class="lp-hero-ctas">
              <RouterLink v-if="isUnlocked" to="/" class="lp-btn lp-btn-primary lp-btn-lg">
                进入工作台 <ArrowRight class="size-4" />
              </RouterLink>
              <template v-else>
                <RouterLink to="/register" class="lp-btn lp-btn-primary lp-btn-lg">
                  <UserPlus class="size-4" /> 凭邀请码注册
                </RouterLink>
                <RouterLink to="/login" class="lp-btn lp-btn-secondary lp-btn-lg">
                  <KeyRound class="size-4" /> 账号登录
                </RouterLink>
              </template>
              <RouterLink to="/docs" class="lp-btn lp-btn-ghost lp-btn-lg">
                <BookOpen class="size-4" /> 查阅开发者文档
              </RouterLink>
            </div>

            <dl class="lp-metrics">
              <div>
                <dt>1-RTT</dt>
                <dd>聚合冷启动预热</dd>
              </div>
              <div>
                <dt>20+</dt>
                <dd>作用域 MCP 工具</dd>
              </div>
              <div>
                <dt>0ms</dt>
                <dd>会话吊销实时生效</dd>
              </div>
            </dl>
          </div>

          <div class="lp-preview-card" aria-label="工作台结构预览">
            <div class="lp-preview-chrome">
              <div class="lp-preview-dots" aria-hidden="true">
                <span /><span /><span />
              </div>
              <span class="lp-preview-title">Learning OS · 知识与执行闭环</span>
              <span class="lp-preview-badge">{{ activeStage.badge }}</span>
            </div>

            <div class="lp-stage-tabs" role="tablist" aria-label="闭环阶段切换">
              <button
                v-for="stage in previewStages"
                :key="stage.id"
                type="button"
                role="tab"
                class="lp-stage-tab"
                :class="{ 'is-active': stage.id === activeStageId }"
                :aria-selected="stage.id === activeStageId"
                @click="activeStageId = stage.id"
              >
                <span class="lp-dot" :style="{ backgroundColor: stage.colorVar }" aria-hidden="true" />
                {{ stage.label }}
              </button>
            </div>

            <div class="lp-preview-body">
              <div class="lp-preview-head">
                <h2>{{ activeStage.headline }}</h2>
                <p>{{ activeStage.summary }}</p>
              </div>

              <ul class="lp-preview-list">
                <li v-for="item in activeStage.items" :key="`${item.code}-${item.title}`" class="lp-preview-row">
                  <span class="lp-dot" :style="{ backgroundColor: item.dotVar }" aria-hidden="true" />
                  <span class="lp-row-code">{{ item.code }}</span>
                  <span class="lp-row-title">{{ item.title }}</span>
                  <span class="lp-row-meta">{{ item.meta }}</span>
                </li>
              </ul>

              <div class="lp-loop-strip" aria-hidden="true">
                <svg viewBox="0 0 520 34" class="lp-loop-svg" fill="none">
                  <line x1="20" y1="17" x2="500" y2="17" stroke="currentColor" stroke-opacity="0.18" stroke-dasharray="4 4" />
                  <circle cx="44" cy="17" r="5" fill="var(--status-gray)" />
                  <circle cx="152" cy="17" r="5" fill="var(--status-blue)" />
                  <circle cx="260" cy="17" r="5" fill="var(--status-purple)" />
                  <circle cx="368" cy="17" r="5" fill="var(--status-green)" />
                  <circle cx="476" cy="17" r="5" fill="var(--accent)" />
                </svg>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section id="workflow" class="lp-section">
        <div class="lp-container">
          <div class="lp-section-head">
            <span class="lp-section-kicker">核心能力</span>
            <h2>为深度学习设计的四重工程基础设施</h2>
            <p>克制、高密度、不绑定重型富文本或黑盒算法——每一层数据模型都清晰可控。</p>
          </div>

          <div class="lp-cap-grid">
            <article v-for="cap in capabilities" :key="cap.title" class="lp-cap-card">
              <div class="lp-cap-top">
                <span class="lp-cap-icon" aria-hidden="true">
                  <component :is="cap.icon" class="size-4" />
                </span>
                <span class="lp-cap-badge">{{ cap.badge }}</span>
              </div>
              <h3>{{ cap.title }}</h3>
              <p>{{ cap.description }}</p>
            </article>
          </div>
        </div>
      </section>

      <section id="ai-mcp" class="lp-section lp-section-subtle">
        <div class="lp-container lp-mcp-grid">
          <div class="lp-mcp-copy">
            <span class="lp-section-kicker">AI &amp; MCP 原生接入</span>
            <h2>让 Claude Code、Cursor、Codex 直接读写你的学习空间</h2>
            <p>
              在工作台 <code>/settings/ai-connections</code> 签发绑定指定工作区与最小权限集合（<code>read</code> /
              <code>capture</code> / <code>write</code> / <code>organize</code>）的 <code>los_mcp_*</code>
              令牌，无需自建中间件即可通过标准 Streamable HTTP MCP 接入任意 AI Agent。
            </p>
            <div class="lp-mcp-actions">
              <RouterLink to="/docs/mcp" class="lp-btn lp-btn-primary">
                <Terminal class="size-4" /> 查看完整 MCP 接入指南
              </RouterLink>
              <RouterLink to="/docs/api" class="lp-btn lp-btn-secondary">
                浏览交互式 OpenAPI 接口
              </RouterLink>
            </div>
          </div>

          <div class="lp-code-card">
            <div class="lp-code-head">
              <span class="font-mono text-xs text-[var(--text-muted)]">mcp.json · 自动适配当前站点域名</span>
              <button type="button" class="lp-copy-btn" @click="copyMcpConfig">
                <Check v-if="copiedMcp" class="size-3.5" />
                <Copy v-else class="size-3.5" />
                {{ copiedMcp ? '已复制' : '复制配置' }}
              </button>
            </div>
            <pre class="lp-code-pre"><code>{{ mcpSnippet }}</code></pre>
          </div>
        </div>
      </section>

      <section id="security" class="lp-section">
        <div class="lp-container">
          <div class="lp-section-head">
            <span class="lp-section-kicker">安全与架构基线</span>
            <h2>面向多用户与自托管场景的零信任边界</h2>
            <p>基于 Spring Boot 3.4 模块化单体与 PostgreSQL 16，全链路契约受自动化架构测试守护。</p>
          </div>

          <div class="lp-sec-grid">
            <div v-for="item in securityHighlights" :key="item.label" class="lp-sec-item">
              <ShieldCheck class="size-4 shrink-0 text-[var(--accent)]" aria-hidden="true" />
              <div>
                <h3>{{ item.label }}</h3>
                <p>{{ item.detail }}</p>
              </div>
            </div>
          </div>
        </div>
      </section>
    </main>

    <footer class="lp-footer">
      <div class="lp-container lp-footer-inner">
        <div class="lp-footer-brand">
          <div class="flex items-center gap-2 font-semibold text-[var(--text-primary)]">
            <Lock class="size-4 text-[var(--accent)]" />
            <span>Learning OS V3.1</span>
          </div>
          <p class="mt-1 text-xs text-[var(--text-muted)]">
            支持 Web 工作台与 Tauri v2 轻量桌面端（全局快捷键快速捕获）。
          </p>
        </div>

        <nav class="lp-footer-links" aria-label="文档快速入口">
          <RouterLink to="/docs/auth">注册与登录接口</RouterLink>
          <RouterLink to="/docs/mcp">MCP AI 接入</RouterLink>
          <RouterLink to="/docs/api">OpenAPI 接口字典</RouterLink>
          <RouterLink to="/docs/self-hosting">私有化部署与桌面端</RouterLink>
        </nav>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.lp-shell {
  min-height: 100%;
  background: var(--bg-app);
  color: var(--text-primary);
  overflow-x: clip;
}

.lp-container {
  width: min(1120px, calc(100% - 2rem));
  margin-inline: auto;
}

.lp-nav {
  position: sticky;
  top: 0;
  z-index: 30;
  border-bottom: 1px solid var(--border-subtle);
  background: color-mix(in srgb, var(--bg-app) 84%, transparent);
  backdrop-filter: blur(12px);
}

.lp-nav-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  min-height: 3.6rem;
}

.lp-brand {
  display: inline-flex;
  align-items: center;
  gap: 0.55rem;
  text-decoration: none;
  color: var(--text-primary);
  font-weight: 650;
  letter-spacing: -0.02em;
}

.lp-brand-mark {
  display: grid;
  place-items: center;
  width: 1.85rem;
  height: 1.85rem;
  border-radius: 8px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface);
  color: var(--accent);
}

.lp-version-pill {
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.68rem;
  color: var(--text-muted);
}

.lp-nav-links {
  display: flex;
  align-items: center;
  gap: 1.25rem;
}

.lp-nav-link {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  font-size: 0.85rem;
  color: var(--text-secondary);
  text-decoration: none;
  transition: color 0.15s ease;
}

.lp-nav-link:hover,
.lp-nav-link-accent {
  color: var(--text-primary);
}

.lp-nav-link-accent {
  font-weight: 550;
}

.lp-nav-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.lp-icon-btn {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease;
}

.lp-icon-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.lp-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.4rem;
  padding: 0.45rem 0.85rem;
  border-radius: 8px;
  border: 1px solid transparent;
  font-size: 0.83rem;
  font-weight: 560;
  text-decoration: none;
  cursor: pointer;
  transition: filter 0.15s ease, background-color 0.15s ease, border-color 0.15s ease;
}

.lp-btn-lg {
  padding: 0.62rem 1.05rem;
  font-size: 0.875rem;
}

.lp-btn-primary {
  background: var(--accent-button);
  color: #ffffff;
}

.lp-btn-primary:hover {
  filter: brightness(1.08);
}

.lp-btn-secondary {
  background: var(--bg-surface);
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.lp-btn-secondary:hover {
  background: var(--bg-surface-hover);
}

.lp-btn-ghost {
  background: transparent;
  border-color: var(--border-subtle);
  color: var(--text-secondary);
}

.lp-btn-ghost:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.lp-hero {
  padding: clamp(3rem, 7vw, 5.25rem) 0 clamp(2.5rem, 6vw, 4.25rem);
  background: radial-gradient(
    ellipse 80% 55% at 50% -10%,
    color-mix(in srgb, var(--accent) 14%, transparent),
    transparent 70%
  );
}

.lp-hero-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  gap: clamp(2rem, 4vw, 3.25rem);
  align-items: center;
}

.lp-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  padding: 0.28rem 0.72rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.78rem;
  color: var(--text-secondary);
}

.lp-hero-title {
  margin-top: 1.1rem;
  font-size: clamp(1.95rem, 4vw, 2.9rem);
  line-height: 1.16;
  font-weight: 700;
  letter-spacing: -0.035em;
}

.lp-gradient-text {
  color: var(--accent);
}

.lp-hero-desc {
  margin-top: 1rem;
  max-width: 54ch;
  font-size: 0.98rem;
  line-height: 1.65;
  color: var(--text-secondary);
}

.lp-hero-ctas {
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem;
  margin-top: 1.5rem;
}

.lp-metrics {
  display: flex;
  flex-wrap: wrap;
  gap: 1.75rem;
  margin-top: 2rem;
  padding-top: 1.25rem;
  border-top: 1px solid var(--border-subtle);
}

.lp-metrics dt {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 1.15rem;
  font-weight: 700;
  color: var(--text-primary);
}

.lp-metrics dd {
  margin: 0.15rem 0 0;
  font-size: 0.78rem;
  color: var(--text-muted);
}

.lp-preview-card {
  border: 1px solid var(--border-subtle);
  border-radius: 14px;
  background: var(--bg-surface);
  box-shadow: 0 22px 60px rgba(0, 0, 0, 0.12);
  overflow: hidden;
}

.lp-preview-chrome {
  display: flex;
  align-items: center;
  gap: 0.65rem;
  padding: 0.7rem 0.95rem;
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-preview-dots {
  display: inline-flex;
  gap: 0.35rem;
}

.lp-preview-dots span {
  width: 0.55rem;
  height: 0.55rem;
  border-radius: 999px;
  background: var(--border-strong);
}

.lp-preview-title {
  font-size: 0.78rem;
  font-weight: 560;
  color: var(--text-secondary);
}

.lp-preview-badge {
  margin-left: auto;
  padding: 0.12rem 0.5rem;
  border-radius: 6px;
  background: var(--accent-soft);
  color: var(--accent);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.7rem;
}

.lp-stage-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 0.35rem;
  padding: 0.65rem 0.85rem;
  border-bottom: 1px solid var(--border-subtle);
}

.lp-stage-tab {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.32rem 0.6rem;
  border-radius: 7px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.76rem;
  font-weight: 540;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}

.lp-stage-tab:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.lp-stage-tab.is-active {
  background: var(--bg-surface-subtle);
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.lp-dot {
  width: 0.48rem;
  height: 0.48rem;
  border-radius: 999px;
  flex-shrink: 0;
}

.lp-preview-body {
  padding: 1rem 1.05rem 0.85rem;
}

.lp-preview-head h2 {
  font-size: 0.96rem;
  font-weight: 640;
  color: var(--text-primary);
}

.lp-preview-head p {
  margin-top: 0.25rem;
  font-size: 0.8rem;
  line-height: 1.5;
  color: var(--text-muted);
}

.lp-preview-list {
  display: grid;
  gap: 0.45rem;
  margin-top: 0.9rem;
  padding: 0;
  list-style: none;
}

.lp-preview-row {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.55rem 0.65rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-size: 0.8rem;
}

.lp-row-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.72rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.lp-row-title {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-primary);
}

.lp-row-meta {
  font-size: 0.72rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.lp-loop-strip {
  margin-top: 0.75rem;
}

.lp-loop-svg {
  width: 100%;
  height: 28px;
  color: var(--text-muted);
}

.lp-section {
  padding: clamp(2.75rem, 6vw, 4.25rem) 0;
}

.lp-section-subtle {
  border-top: 1px solid var(--border-subtle);
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-section-head {
  max-width: 62ch;
}

.lp-section-kicker {
  display: inline-block;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  color: var(--accent);
}

.lp-section-head h2,
.lp-mcp-copy h2 {
  margin-top: 0.4rem;
  font-size: clamp(1.4rem, 2.8vw, 1.95rem);
  font-weight: 680;
  letter-spacing: -0.028em;
  line-height: 1.25;
}

.lp-section-head p,
.lp-mcp-copy p {
  margin-top: 0.55rem;
  font-size: 0.92rem;
  line-height: 1.65;
  color: var(--text-secondary);
}

.lp-cap-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1rem;
  margin-top: 1.85rem;
}

.lp-cap-card {
  padding: 1.25rem;
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.lp-cap-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
}

.lp-cap-icon {
  display: grid;
  place-items: center;
  width: 2.15rem;
  height: 2.15rem;
  border-radius: 9px;
  background: var(--accent-soft);
  color: var(--accent);
}

.lp-cap-badge {
  padding: 0.14rem 0.5rem;
  border-radius: 6px;
  border: 1px solid var(--border-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.72rem;
  color: var(--text-muted);
}

.lp-cap-card h3 {
  margin-top: 0.9rem;
  font-size: 1rem;
  font-weight: 630;
}

.lp-cap-card p {
  margin-top: 0.45rem;
  font-size: 0.86rem;
  line-height: 1.62;
  color: var(--text-secondary);
}

.lp-mcp-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 2rem;
  align-items: center;
}

.lp-mcp-copy code {
  padding: 0.1rem 0.35rem;
  border-radius: 5px;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  font-size: 0.82em;
}

.lp-mcp-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem;
  margin-top: 1.25rem;
}

.lp-code-card {
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  overflow: hidden;
}

.lp-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0.6rem 0.85rem;
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-copy-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  padding: 0.25rem 0.55rem;
  border-radius: 6px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 0.74rem;
  cursor: pointer;
}

.lp-copy-btn:hover {
  color: var(--text-primary);
  border-color: var(--border-strong);
}

.lp-code-pre {
  margin: 0;
  padding: 1rem;
  overflow-x: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.8rem;
  line-height: 1.6;
  color: var(--text-primary);
}

.lp-sec-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.9rem;
  margin-top: 1.65rem;
}

.lp-sec-item {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
  padding: 1rem 1.1rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.lp-sec-item h3 {
  font-size: 0.92rem;
  font-weight: 620;
}

.lp-sec-item p {
  margin-top: 0.25rem;
  font-size: 0.82rem;
  line-height: 1.55;
  color: var(--text-secondary);
}

.lp-footer {
  border-top: 1px solid var(--border-subtle);
  padding: 1.75rem 0 2.25rem;
  background: var(--bg-surface-subtle);
}

.lp-footer-inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.lp-footer-links {
  display: flex;
  flex-wrap: wrap;
  gap: 1.15rem;
}

.lp-footer-links a {
  font-size: 0.82rem;
  color: var(--text-secondary);
  text-decoration: none;
}

.lp-footer-links a:hover {
  color: var(--text-primary);
}

@media (max-width: 900px) {
  .lp-nav-links {
    display: none;
  }

  .lp-hero-grid,
  .lp-mcp-grid,
  .lp-cap-grid,
  .lp-sec-grid {
    grid-template-columns: 1fr;
  }
}
</style>
