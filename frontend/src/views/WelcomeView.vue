<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowRight,
  BookOpen,
  CalendarRange,
  Check,
  ChevronRight,
  Copy,
  Cpu,
  FolderTree,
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
  step: string
  label: string
  badge: string
  colorVar: string
  sidebarActive: string
  breadcrumb: string[]
  headline: string
  summary: string
  items: Array<{
    code: string
    title: string
    tag: string
    meta: string
    dotVar: string
    active?: boolean
  }>
  inspector: {
    kind: string
    title: string
    badge: string
    badgeColorVar: string
    excerpt: string
    metaRows: Array<{ label: string; value: string }>
    footerNote: string
  }
}

const previewStages: PreviewStage[] = [
  {
    id: 'inbox',
    step: '01',
    label: '全局捕获',
    badge: 'C / ⌘⇧Space',
    colorVar: 'var(--status-gray)',
    sidebarActive: 'inbox',
    breadcrumb: ['工作台', '收件箱'],
    headline: '灵感 0 阻力入箱，不打断阅读与编码心流',
    summary: '浏览器按 C 键或桌面端全局呼出悬浮输入框，先把想法安全接住，稍后再从容归入知识树。',
    items: [
      {
        code: 'INB-14',
        title: '精读 Raft 论文 §5.4 领导人完备性证明',
        tag: '高优',
        meta: '刚刚 · 桌面端捕获',
        dotVar: 'var(--status-blue)',
        active: true,
      },
      {
        code: 'INB-13',
        title: '整理 PostgreSQL MVCC 与 Vacuum 笔记',
        tag: '待归类',
        meta: '12 分钟前',
        dotVar: 'var(--status-gray)',
      },
      {
        code: 'INB-12',
        title: '对比 HTTP/3 QUIC 0-RTT 重放防护边界',
        tag: '论文片段',
        meta: '今天 09:40',
        dotVar: 'var(--status-yellow)',
      },
    ],
    inspector: {
      kind: '快速归类检查器',
      title: '精读 Raft 论文 §5.4 领导人完备性证明',
      badge: '待归位',
      badgeColorVar: 'var(--status-gray)',
      excerpt: '建议归入「分布式系统 / 共识协议」，并绑定到当前周冲刺周期 W48。',
      metaRows: [
        { label: '捕获来源', value: 'Desktop ⌘⇧Space' },
        { label: '目标板块', value: '分布式系统 / 共识协议' },
        { label: '快捷操作', value: 'M 归板块 · H 暂缓' },
      ],
      footerNote: '归类后自动生成任务编号，Inbox 保持清零状态。',
    },
  },
  {
    id: 'tree',
    step: '02',
    label: '知识树 & 图谱',
    badge: '五色状态聚合',
    colorVar: 'var(--status-blue)',
    sidebarActive: 'tree-consensus',
    breadcrumb: ['知识树', '分布式系统', '共识协议'],
    headline: '无限层级知识板块 + 五色进度自动聚合',
    summary: '将零散任务沉淀到长期学科骨架中，父节点自动向上汇总子树状态，全局进度一眼看穿。',
    items: [
      {
        code: 'SYS-14',
        title: '实现 Raft Leader Election 与心跳超时',
        tag: '进行中',
        meta: '6.824 Lab 2A',
        dotVar: 'var(--status-blue)',
        active: true,
      },
      {
        code: 'SYS-09',
        title: '梳理 LSM-Tree Compaction 写放大权衡',
        tag: '待复核',
        meta: '含 2 条双向链接',
        dotVar: 'var(--status-yellow)',
      },
      {
        code: 'SYS-03',
        title: 'TCP BBR 拥塞控制状态机推导',
        tag: '已完成',
        meta: '绿灯收敛',
        dotVar: 'var(--status-green)',
      },
    ],
    inspector: {
      kind: '知识节点状态聚合',
      title: '分布式系统 / 共识协议',
      badge: '进行中 · 蓝灯',
      badgeColorVar: 'var(--status-blue)',
      excerpt: '当前子树共 12 项有效任务：已完成 7 项、进行中 2 项、待复核 1 项，已关联 3 个双向知识节点。',
      metaRows: [
        { label: '聚合规则', value: '蓝 > 黄 > 绿 > 紫 > 灰' },
        { label: '节点工作流', value: '继承工作空间默认' },
        { label: '关联图谱', value: 'WAL 日志 · 线性一致性' },
      ],
      footerNote: '点击任意节点可按需展开局部 2 跳关系图谱。',
    },
  },
  {
    id: 'cycles',
    step: '03',
    label: '周期里程碑',
    badge: 'Cycles',
    colorVar: 'var(--status-purple)',
    sidebarActive: 'planning',
    breadcrumb: ['规划与复习', 'W48 · 数据库内核攻坚'],
    headline: '按学习周期从容推进，告别机械打卡焦虑',
    summary: '横向组织两周周期与关键里程碑，绝不打乱任务原有知识板块归属，未完成项支持一键顺延。',
    items: [
      {
        code: 'CYC-48',
        title: 'W48 · 数据库内核与共识攻坚',
        tag: '活跃周期',
        meta: '6 / 8 已完成 (75%)',
        dotVar: 'var(--status-blue)',
        active: true,
      },
      {
        code: 'MLS-04',
        title: '里程碑：独立通过 MIT 6.824 Lab 2B 全部单测',
        tag: '12月20日',
        meta: '关联 5 项任务',
        dotVar: 'var(--status-purple)',
      },
      {
        code: 'CYC-47',
        title: 'W47 · 存储引擎与索引结构',
        tag: '已归档',
        meta: '100% 达成',
        dotVar: 'var(--status-green)',
      },
    ],
    inspector: {
      kind: '周期推进检查器',
      title: 'W48 · 数据库内核与共识攻坚',
      badge: '剩余 3 天',
      badgeColorVar: 'var(--status-purple)',
      excerpt: '本周聚焦存储与共识主线，剩余 2 项任务均无前置阻塞，可平滑收官或顺延至 W49。',
      metaRows: [
        { label: '时间范围', value: '12-14 ~ 12-20' },
        { label: '完成进度', value: '6 / 8 任务（75%）' },
        { label: '顺延策略', value: '一键滚入下一周期' },
      ],
      footerNote: '任务可跨周期推进，主知识归属始终保持稳定。',
    },
  },
  {
    id: 'feynman',
    step: '04',
    label: '费曼复述',
    badge: 'Review',
    colorVar: 'var(--status-green)',
    sidebarActive: 'feynman',
    breadcrumb: ['分布式系统', '共识协议', '费曼复述'],
    headline: '用自己的话讲清楚，才是真正掌握',
    summary: '独立 Markdown 复述记录与 Solid / Fuzzy / Revisit 掌握度自评，绝不污染或重置任务完成状态。',
    items: [
      {
        code: 'REV-21',
        title: '为什么 Raft 不能直接提交前任任期的日志条目？',
        tag: 'Solid',
        meta: '下次复习 +14 天',
        dotVar: 'var(--status-green)',
        active: true,
      },
      {
        code: 'REV-19',
        title: 'B+Tree 并发 Latch Crabbing 如何避免死锁？',
        tag: 'Fuzzy',
        meta: '3 天后复盘',
        dotVar: 'var(--status-yellow)',
      },
      {
        code: 'REV-15',
        title: 'Write-Ahead Log 崩溃恢复的 Redo / Undo 顺序',
        tag: 'Revisit',
        meta: '今日到期温习',
        dotVar: 'var(--status-purple)',
      },
    ],
    inspector: {
      kind: '费曼复述记录',
      title: 'Figure 8 日志提交安全性推演',
      badge: 'Solid · 已掌握',
      badgeColorVar: 'var(--status-green)',
      excerpt: '“只有当当前任期的新日志被复制到多数派后，之前任期的日志才会通过日志匹配性质被间接安全提交……”',
      metaRows: [
        { label: '掌握度结论', value: 'Solid（清晰流畅）' },
        { label: '复盘排期', value: '14 天后抽检' },
        { label: '知识归档', value: '支持一键归档 Notion' },
      ],
      footerNote: '复述历史按时间线沉淀，随时回看理解演化轨迹。',
    },
  },
  {
    id: 'mcp',
    step: '05',
    label: 'AI MCP 联动',
    badge: 'MCP + SSE',
    colorVar: 'var(--accent)',
    sidebarActive: 'mcp',
    breadcrumb: ['设置', 'AI 连接与 MCP', '实时事件流'],
    headline: 'AI Agent 原生协作，工作台毫秒级实时同步',
    summary: '在 Claude Code、Cursor 或 Codex 中直接读写你的知识树与复述记录，写入后浏览器零刷新生效。',
    items: [
      {
        code: 'MCP',
        title: 'capture_inbox("整理 Raft Snapshot 安装边界")',
        tag: '200 OK',
        meta: 'Claude Code · 18ms',
        dotVar: 'var(--status-blue)',
        active: true,
      },
      {
        code: 'MCP',
        title: 'record_learning_review(outcome="solid")',
        tag: '已写入',
        meta: 'Cursor Agent',
        dotVar: 'var(--status-green)',
      },
      {
        code: 'SSE',
        title: 'workspace_changed · 浏览器工作台已自动刷新',
        tag: '实时同步',
        meta: 'AI 已同步更新',
        dotVar: 'var(--status-purple)',
      },
    ],
    inspector: {
      kind: 'MCP 实时同步检查器',
      title: 'AI 已同步更新',
      badge: 'SSE 在线',
      badgeColorVar: 'var(--accent)',
      excerpt: 'Claude Code 刚刚通过最小权限令牌写入了 1 条复述记录，当前工作区视图已在 40ms 内无感刷新。',
      metaRows: [
        { label: 'MCP 端点', value: '/mcp (Streamable HTTP)' },
        { label: '授权范围', value: 'read · capture · write' },
        { label: '内置工具', value: '25 个受控学习工具' },
      ],
      footerNote: '严禁暴露永久删除或权限修改接口，所有操作留痕审计。',
    },
  },
]

const sidebarNodes = [
  { id: 'inbox', label: '收件箱', count: '3', dotVar: 'var(--status-gray)' },
  { id: 'planning', label: '规划与复习', count: 'W48', dotVar: 'var(--status-purple)' },
  { id: 'tree-consensus', label: '分布式 / 共识协议', count: '7/12', dotVar: 'var(--status-blue)' },
  { id: 'feynman', label: '费曼复述库', count: 'Solid', dotVar: 'var(--status-green)' },
  { id: 'mcp', label: 'AI MCP 同步', count: 'Live', dotVar: 'var(--accent)' },
]

const activeStageId = ref<PreviewStageId>('tree')
const activeStageIndex = computed(() =>
  Math.max(0, previewStages.findIndex((stage) => stage.id === activeStageId.value)),
)
const activeStage = computed(() => previewStages[activeStageIndex.value] ?? previewStages[0]!)

function handleStageKeydown(event: KeyboardEvent) {
  if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') return
  event.preventDefault()
  const delta = event.key === 'ArrowRight' ? 1 : -1
  const nextIndex = (activeStageIndex.value + delta + previewStages.length) % previewStages.length
  activeStageId.value = previewStages[nextIndex]!.id
}

const securityHighlights = [
  {
    label: '多用户 JWT + 可吊销会话',
    detail: 'HS256 Access JWT + 数据库持久化 Refresh Rotation 与重放整族熔断，Web 与桌面端双通道隔离。',
  },
  {
    label: '0ms 即时踢下线与缓存驱逐',
    detail: '登出、踢设备、改密、停用账号立即驱逐后端热缓存、清空本地快照并断开 SSE 长连接。',
  },
  {
    label: 'Modulith 边界与租户隔离',
    detail: 'Spring Boot 3.4 十大业务模块包边界受架构单测守护，PostgreSQL 复合外键防跨空间关联。',
  },
  {
    label: 'AES-256-GCM 凭据加密',
    detail: 'Notion 等外部集成凭据随机 IV 加密落库，出站请求严格校验 HTTPS 与域名白名单。',
  },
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
          <span class="lp-version-pill">V3.2</span>
        </RouterLink>

        <nav class="lp-nav-links" aria-label="主导航">
          <a href="#preview" class="lp-nav-link">交互预览</a>
          <a href="#bento" class="lp-nav-link">核心能力</a>
          <a href="#ai-mcp" class="lp-nav-link">AI &amp; MCP</a>
          <a href="#security" class="lp-nav-link">开发者与安全</a>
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
      <!-- HERO SECTION -->
      <section id="preview" class="lp-hero">
        <div class="lp-container">
          <div class="lp-hero-header">
            <div class="lp-eyebrow">
              <Sparkles class="size-3.5" />
              <span>面向长期学习者与 AI 伴学时代的个人学习操作系统</span>
            </div>
            <h1 class="lp-hero-title">
              把每一次灵光乍现，<br />
              沉淀为<span class="lp-gradient-text">清晰可控的知识体系</span>
            </h1>
            <p class="lp-hero-desc">
              从 0 阻力捕获碎片、搭建无限层级知识树，到按周期稳步推进、费曼复述检验真知，再与你的 AI 编程助手实时同步——让深度学习不再焦虑失控。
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
                <BookOpen class="size-4" /> 浏览开发者文档
              </RouterLink>
            </div>
          </div>

          <!-- 5-STAGE PILL SWITCHER -->
          <div
            class="lp-stage-bar"
            role="tablist"
            aria-label="学习闭环交互演示切换"
            @keydown="handleStageKeydown"
          >
            <button
              v-for="stage in previewStages"
              :key="stage.id"
              type="button"
              role="tab"
              class="lp-stage-pill"
              :class="{ 'is-active': stage.id === activeStageId }"
              :aria-selected="stage.id === activeStageId"
              @click="activeStageId = stage.id"
            >
              <span class="lp-stage-step">{{ stage.step }}</span>
              <span class="lp-dot" :style="{ backgroundColor: stage.colorVar }" aria-hidden="true" />
              <span>{{ stage.label }}</span>
            </button>
          </div>

          <!-- INTERACTIVE 3-COLUMN MACOS APP FRAME -->
          <div class="lp-app-frame" aria-label="Learning OS 三栏工作台交互预览">
            <div class="lp-window-bar">
              <div class="lp-traffic-lights" aria-hidden="true">
                <span class="lp-tl-red" />
                <span class="lp-tl-yellow" />
                <span class="lp-tl-green" />
              </div>

              <div class="lp-window-breadcrumb">
                <template v-for="(crumb, idx) in activeStage.breadcrumb" :key="crumb">
                  <ChevronRight v-if="idx > 0" class="size-3 text-[var(--text-muted)]" />
                  <span :class="{ 'text-[var(--text-primary)] font-medium': idx === activeStage.breadcrumb.length - 1 }">
                    {{ crumb }}
                  </span>
                </template>
              </div>

              <span class="lp-window-badge">{{ activeStage.badge }}</span>
            </div>

            <div class="lp-app-grid">
              <!-- LEFT MINI SIDEBAR -->
              <aside class="lp-mini-sidebar" aria-label="微缩知识树侧栏">
                <div class="lp-mini-ws">
                  <span class="lp-mini-ws-avatar">L</span>
                  <div class="min-w-0">
                    <div class="truncate text-xs font-semibold text-[var(--text-primary)]">计算机科学主空间</div>
                    <div class="text-[10px] text-[var(--text-muted)]">实时同步 · 在线</div>
                  </div>
                </div>

                <div class="lp-mini-group-label">工作台与知识树</div>
                <ul class="lp-mini-nav">
                  <li v-for="node in sidebarNodes" :key="node.id">
                    <button
                      type="button"
                      class="lp-mini-nav-item"
                      :class="{ 'is-active': activeStage.sidebarActive === node.id }"
                      @click="activeStageId = node.id === 'inbox' ? 'inbox' : node.id === 'planning' ? 'cycles' : node.id === 'feynman' ? 'feynman' : node.id === 'mcp' ? 'mcp' : 'tree'"
                    >
                      <span class="lp-dot" :style="{ backgroundColor: node.dotVar }" aria-hidden="true" />
                      <span class="truncate">{{ node.label }}</span>
                      <span class="lp-mini-count">{{ node.count }}</span>
                    </button>
                  </li>
                </ul>
              </aside>

              <!-- CENTER MAIN VIEW -->
              <div class="lp-mini-main">
                <div class="lp-mini-main-head">
                  <h2>{{ activeStage.headline }}</h2>
                  <p>{{ activeStage.summary }}</p>
                </div>

                <ul class="lp-mini-list">
                  <li
                    v-for="item in activeStage.items"
                    :key="`${item.code}-${item.title}`"
                    class="lp-mini-row"
                    :class="{ 'is-highlighted': item.active }"
                  >
                    <span class="lp-dot" :style="{ backgroundColor: item.dotVar }" aria-hidden="true" />
                    <span class="lp-mini-code">{{ item.code }}</span>
                    <span class="lp-mini-title">{{ item.title }}</span>
                    <span class="lp-mini-tag">{{ item.tag }}</span>
                    <span class="lp-mini-meta">{{ item.meta }}</span>
                  </li>
                </ul>
              </div>

              <!-- RIGHT INSPECTOR -->
              <aside class="lp-mini-inspector" aria-label="右侧详情检查器">
                <div class="lp-insp-kicker">{{ activeStage.inspector.kind }}</div>
                <div class="lp-insp-title-row">
                  <h3>{{ activeStage.inspector.title }}</h3>
                  <span
                    class="lp-insp-pill"
                    :style="{
                      borderColor: `color-mix(in srgb, ${activeStage.inspector.badgeColorVar} 35%, transparent)`,
                      color: activeStage.inspector.badgeColorVar,
                    }"
                  >
                    {{ activeStage.inspector.badge }}
                  </span>
                </div>
                <p class="lp-insp-excerpt">{{ activeStage.inspector.excerpt }}</p>

                <dl class="lp-insp-meta">
                  <div v-for="row in activeStage.inspector.metaRows" :key="row.label" class="lp-insp-meta-row">
                    <dt>{{ row.label }}</dt>
                    <dd>{{ row.value }}</dd>
                  </div>
                </dl>

                <p class="lp-insp-foot">{{ activeStage.inspector.footerNote }}</p>
              </aside>
            </div>
          </div>
        </div>
      </section>

      <!-- BENTO GRID CAPABILITIES -->
      <section id="bento" class="lp-section">
        <div class="lp-container">
          <div class="lp-section-head">
            <span class="lp-section-kicker">核心体验</span>
            <h2>克制、高密度、为深度学习打磨的四大闭环模块</h2>
            <p>没有花哨冗余的功能堆砌，每一个视图都围绕“降低认知摩擦、沉淀真实掌握”而设计。</p>
          </div>

          <div class="lp-bento-grid">
            <!-- BENTO 1: LARGE CARD (7 cols) - Quick Capture -->
            <article class="lp-bento-card lp-bento-wide-left">
              <div class="lp-bento-head">
                <span class="lp-bento-icon"><Inbox class="size-4" /></span>
                <span class="lp-bento-badge">全局速记</span>
              </div>
              <h3>秒级捕获，随时接住阅读与编码中的灵光</h3>
              <p>
                浏览器内按 <code>C</code> 键，或在 Tauri 桌面端任意界面按下全局快捷键即可呼出悬浮输入框，零切换成本入箱，稍后再统一归位。
              </p>

              <div class="lp-visual-capture" aria-hidden="true">
                <div class="lp-kbd-row">
                  <kbd class="lp-kbd">⌘</kbd>
                  <kbd class="lp-kbd">⇧</kbd>
                  <kbd class="lp-kbd lp-kbd-space">Space</kbd>
                  <span class="text-xs text-[var(--text-muted)]">全局悬浮捕获</span>
                </div>
                <div class="lp-capture-box">
                  <span class="lp-dot" style="background: var(--accent)" />
                  <span class="lp-capture-text">整理 Raft §5.4 领导人完备性反证法推导</span>
                  <span class="lp-capture-enter">↵ 入箱</span>
                </div>
              </div>
            </article>

            <!-- BENTO 2: MEDIUM CARD (5 cols) - Five-Color Tree -->
            <article class="lp-bento-card lp-bento-narrow-right">
              <div class="lp-bento-head">
                <span class="lp-bento-icon"><FolderTree class="size-4" /></span>
                <span class="lp-bento-badge">五色状态机</span>
              </div>
              <h3>知识树状态呼吸灯聚合</h3>
              <p>无限层级学科板块，子任务推进自动向上点亮父节点五色状态灯，兼顾局部深入与全局视野。</p>

              <div class="lp-visual-tree" aria-hidden="true">
                <div class="lp-vtree-row">
                  <span class="lp-pulse-dot" style="--dot-color: var(--status-blue)" />
                  <span class="font-medium text-[var(--text-primary)]">分布式系统</span>
                  <span class="ml-auto font-mono text-[11px] text-[var(--status-blue)]">进行中</span>
                </div>
                <div class="lp-vtree-row lp-vtree-indent">
                  <span class="lp-dot" style="background: var(--status-yellow)" />
                  <span>共识协议 · Raft</span>
                  <span class="ml-auto font-mono text-[11px] text-[var(--status-yellow)]">待复核</span>
                </div>
                <div class="lp-vtree-row lp-vtree-indent">
                  <span class="lp-dot" style="background: var(--status-green)" />
                  <span>网络协议 · TCP</span>
                  <span class="ml-auto font-mono text-[11px] text-[var(--status-green)]">已收敛</span>
                </div>
                <div class="lp-vtree-row lp-vtree-indent">
                  <span class="lp-dot" style="background: var(--status-purple)" />
                  <span>存储引擎 · LSM</span>
                  <span class="ml-auto font-mono text-[11px] text-[var(--status-purple)]">部分完成</span>
                </div>
              </div>
            </article>

            <!-- BENTO 3: MEDIUM CARD (5 cols) - Feynman Mastery -->
            <article class="lp-bento-card lp-bento-narrow-left">
              <div class="lp-bento-head">
                <span class="lp-bento-icon"><CalendarRange class="size-4" /></span>
                <span class="lp-bento-badge">费曼复述</span>
              </div>
              <h3>独立复述检验，追踪真实掌握度</h3>
              <p>用自己的语言写下核心推演，独立标记掌握程度并自动安排下次温习，绝不污染或回退任务完成态。</p>

              <div class="lp-visual-mastery" aria-hidden="true">
                <div class="lp-mastery-bar">
                  <span class="lp-mastery-seg lp-m-solid" style="width: 56%" />
                  <span class="lp-mastery-seg lp-m-fuzzy" style="width: 28%" />
                  <span class="lp-mastery-seg lp-m-revisit" style="width: 16%" />
                </div>
                <div class="lp-mastery-legend">
                  <span><i style="background: var(--status-green)" /> Solid 56%</span>
                  <span><i style="background: var(--status-yellow)" /> Fuzzy 28%</span>
                  <span><i style="background: var(--status-purple)" /> Revisit 16%</span>
                </div>
              </div>
            </article>

            <!-- BENTO 4: WIDE CARD (7 cols) - AI & MCP Bidirectional Pulse -->
            <article class="lp-bento-card lp-bento-wide-right">
              <div class="lp-bento-head">
                <span class="lp-bento-icon"><Cpu class="size-4" /></span>
                <span class="lp-bento-badge">原生 MCP</span>
              </div>
              <h3>与 Claude Code / Cursor 双向协作，实时同步</h3>
              <p>
                在写代码或读论文时，直接让 AI Agent 帮你检索知识树、记录费曼复述或创建待办，工作台通过 SSE 实时流自动更新。
              </p>

              <div class="lp-visual-mcp" aria-hidden="true">
                <div class="lp-mcp-node">
                  <Terminal class="size-4 text-[var(--accent)]" />
                  <span>Claude Code / Cursor</span>
                </div>
                <div class="lp-mcp-wire">
                  <span class="lp-mcp-wire-label">/mcp · JSON-RPC &amp; SSE</span>
                  <div class="lp-mcp-wire-track">
                    <span class="lp-mcp-pulse" />
                  </div>
                </div>
                <div class="lp-mcp-node">
                  <Network class="size-4 text-[var(--status-green)]" />
                  <span>Learning OS 工作台</span>
                </div>
              </div>
            </article>
          </div>
        </div>
      </section>

      <!-- AI & MCP QUICK SNIPPET -->
      <section id="ai-mcp" class="lp-section lp-section-subtle">
        <div class="lp-container lp-mcp-grid">
          <div class="lp-mcp-copy">
            <span class="lp-section-kicker">AI &amp; MCP 原生接入</span>
            <h2>一行配置，把你的知识库接入任意 AI 编程助手</h2>
            <p>
              在工作台 <code>/settings/ai-connections</code> 签发绑定工作区与最小权限的
              <code>los_mcp_*</code> 令牌，无需部署任何中转桥接即可直接连接。
            </p>
            <div class="lp-mcp-actions">
              <RouterLink to="/docs/mcp" class="lp-btn lp-btn-primary">
                <Terminal class="size-4" /> 查看完整 MCP 接入指南
              </RouterLink>
              <RouterLink to="/docs/api" class="lp-btn lp-btn-secondary">
                浏览交互式 OpenAPI 字典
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

      <!-- DEVELOPER & SECURITY ARCHITECTURE -->
      <section id="security" class="lp-section">
        <div class="lp-container">
          <div class="lp-section-head">
            <span class="lp-section-kicker">开发者与安全架构</span>
            <h2>面向多用户与自托管场景的零信任工程基线</h2>
            <p>基于 Spring Boot 3.4 模块化单体、PostgreSQL 16 与并发聚合启动架构，全链路契约受自动化测试守护。</p>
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

      <!-- BOTTOM CTA -->
      <section class="lp-cta-section">
        <div class="lp-container">
          <div class="lp-cta-box">
            <div>
              <h2>准备好搭建你的长期学习操作系统了吗？</h2>
              <p>输入管理员分享的邀请码即可初始化专属空间，或先查阅开放的开发者接口与自托管文档。</p>
            </div>
            <div class="lp-cta-actions">
              <RouterLink v-if="isUnlocked" to="/" class="lp-btn lp-btn-primary lp-btn-lg">
                进入工作台 <ArrowRight class="size-4" />
              </RouterLink>
              <RouterLink v-else to="/register" class="lp-btn lp-btn-primary lp-btn-lg">
                <UserPlus class="size-4" /> 凭邀请码一键注册
              </RouterLink>
              <RouterLink to="/docs" class="lp-btn lp-btn-secondary lp-btn-lg">
                <BookOpen class="size-4" /> 探索 /docs 接口文档
              </RouterLink>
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
            <span>Learning OS V3.2</span>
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
  width: min(1140px, calc(100% - 2rem));
  margin-inline: auto;
}

.lp-nav {
  position: sticky;
  top: 0;
  z-index: 30;
  border-bottom: 1px solid var(--border-subtle);
  background: color-mix(in srgb, var(--bg-app) 84%, transparent);
  backdrop-filter: blur(14px);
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
  font-size: 0.84rem;
  color: var(--text-secondary);
  text-decoration: none;
  transition: color 0.15s ease;
}

.lp-nav-link:hover,
.lp-nav-link-accent {
  color: var(--text-primary);
}

.lp-nav-link-accent {
  font-weight: 560;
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
  padding: 0.46rem 0.88rem;
  border-radius: 8px;
  border: 1px solid transparent;
  font-size: 0.83rem;
  font-weight: 560;
  text-decoration: none;
  cursor: pointer;
  transition: filter 0.15s ease, background-color 0.15s ease, border-color 0.15s ease;
}

.lp-btn-lg {
  padding: 0.64rem 1.15rem;
  font-size: 0.88rem;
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

/* HERO */
.lp-hero {
  padding: clamp(2.8rem, 6vw, 4.75rem) 0 clamp(2.5rem, 5vw, 4rem);
  background:
    radial-gradient(ellipse 75% 48% at 50% -8%, color-mix(in srgb, var(--accent) 15%, transparent), transparent 72%);
}

.lp-hero-header {
  max-width: 48rem;
  margin-inline: auto;
  text-align: center;
}

.lp-eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  padding: 0.3rem 0.8rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.78rem;
  color: var(--text-secondary);
}

.lp-hero-title {
  margin-top: 1.15rem;
  font-size: clamp(2.05rem, 4.4vw, 3.25rem);
  line-height: 1.14;
  font-weight: 720;
  letter-spacing: -0.035em;
}

.lp-gradient-text {
  color: var(--accent);
}

.lp-hero-desc {
  margin: 1.05rem auto 0;
  max-width: 58ch;
  font-size: 0.98rem;
  line-height: 1.7;
  color: var(--text-secondary);
}

.lp-hero-ctas {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.65rem;
  margin-top: 1.6rem;
}

/* 5-STAGE PILLS */
.lp-stage-bar {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 0.45rem;
  margin: 2.35rem auto 1rem;
}

.lp-stage-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.42rem;
  padding: 0.42rem 0.8rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 0.79rem;
  font-weight: 540;
  cursor: pointer;
  transition: border-color 0.15s ease, background-color 0.15s ease, color 0.15s ease, transform 0.15s ease;
}

.lp-stage-pill:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.lp-stage-pill.is-active {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--text-primary);
  font-weight: 600;
}

.lp-stage-step {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.68rem;
  color: var(--text-muted);
}

.lp-dot {
  width: 0.46rem;
  height: 0.46rem;
  border-radius: 999px;
  flex-shrink: 0;
}

/* 3-COLUMN INTERACTIVE APP FRAME */
.lp-app-frame {
  border: 1px solid var(--border-strong);
  border-radius: 16px;
  background: var(--bg-surface);
  box-shadow:
    0 24px 70px rgba(0, 0, 0, 0.16),
    0 1px 0 color-mix(in srgb, var(--text-primary) 6%, transparent) inset;
  overflow: hidden;
}

.lp-window-bar {
  display: flex;
  align-items: center;
  gap: 0.85rem;
  padding: 0.68rem 1rem;
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-traffic-lights {
  display: inline-flex;
  gap: 0.4rem;
}

.lp-traffic-lights span {
  width: 0.62rem;
  height: 0.62rem;
  border-radius: 999px;
}

.lp-tl-red { background: #ef4444; opacity: 0.82; }
.lp-tl-yellow { background: #f59e0b; opacity: 0.82; }
.lp-tl-green { background: #22c55e; opacity: 0.82; }

.lp-window-breadcrumb {
  display: flex;
  align-items: center;
  gap: 0.3rem;
  font-size: 0.76rem;
  color: var(--text-secondary);
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
}

.lp-window-badge {
  margin-left: auto;
  padding: 0.14rem 0.52rem;
  border-radius: 6px;
  background: var(--accent-soft);
  color: var(--accent);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.7rem;
  font-weight: 600;
  flex-shrink: 0;
}

.lp-app-grid {
  display: grid;
  grid-template-columns: 205px minmax(0, 1.35fr) minmax(240px, 0.88fr);
  min-height: 315px;
}

.lp-mini-sidebar {
  padding: 0.9rem 0.75rem;
  border-right: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  display: grid;
  align-content: start;
  gap: 0.65rem;
}

.lp-mini-ws {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.35rem 0.4rem;
  border-radius: 8px;
}

.lp-mini-ws-avatar {
  display: grid;
  place-items: center;
  width: 1.6rem;
  height: 1.6rem;
  border-radius: 6px;
  background: var(--accent-button);
  color: #ffffff;
  font-size: 0.72rem;
  font-weight: 700;
  flex-shrink: 0;
}

.lp-mini-group-label {
  padding-inline: 0.45rem;
  font-size: 0.68rem;
  font-weight: 600;
  letter-spacing: 0.03em;
  color: var(--text-muted);
}

.lp-mini-nav {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 0.2rem;
}

.lp-mini-nav-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 0.48rem;
  padding: 0.42rem 0.5rem;
  border-radius: 7px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.76rem;
  text-align: left;
  cursor: pointer;
  transition: background-color 0.14s ease, color 0.14s ease;
}

.lp-mini-nav-item:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.lp-mini-nav-item.is-active {
  background: var(--bg-surface);
  border-color: var(--border-subtle);
  color: var(--text-primary);
  font-weight: 600;
}

.lp-mini-count {
  margin-left: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.66rem;
  color: var(--text-muted);
}

.lp-mini-main {
  padding: 1.1rem 1.2rem;
  border-right: 1px solid var(--border-subtle);
  display: grid;
  align-content: start;
  gap: 0.9rem;
}

.lp-mini-main-head h2 {
  font-size: 0.98rem;
  font-weight: 650;
  letter-spacing: -0.015em;
  color: var(--text-primary);
}

.lp-mini-main-head p {
  margin-top: 0.28rem;
  font-size: 0.8rem;
  line-height: 1.55;
  color: var(--text-secondary);
}

.lp-mini-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 0.45rem;
}

.lp-mini-row {
  display: flex;
  align-items: center;
  gap: 0.52rem;
  padding: 0.58rem 0.7rem;
  border-radius: 9px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-size: 0.79rem;
}

.lp-mini-row.is-highlighted {
  border-color: color-mix(in srgb, var(--accent) 42%, var(--border-subtle));
  background: color-mix(in srgb, var(--accent-soft) 55%, var(--bg-surface));
}

.lp-mini-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.7rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.lp-mini-title {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 540;
  color: var(--text-primary);
}

.lp-mini-tag {
  padding: 0.1rem 0.4rem;
  border-radius: 5px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.68rem;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.lp-mini-meta {
  font-size: 0.7rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.lp-mini-inspector {
  padding: 1.05rem 1.05rem;
  background: var(--bg-surface);
  display: grid;
  align-content: start;
  gap: 0.75rem;
}

.lp-insp-kicker {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.68rem;
  font-weight: 600;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.lp-insp-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.45rem;
}

.lp-insp-title-row h3 {
  font-size: 0.86rem;
  font-weight: 640;
  color: var(--text-primary);
}

.lp-insp-pill {
  padding: 0.1rem 0.45rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  font-size: 0.68rem;
  font-weight: 600;
}

.lp-insp-excerpt {
  font-size: 0.78rem;
  line-height: 1.58;
  color: var(--text-secondary);
}

.lp-insp-meta {
  display: grid;
  gap: 0.4rem;
  padding-top: 0.65rem;
  border-top: 1px solid var(--border-subtle);
}

.lp-insp-meta-row {
  display: flex;
  justify-content: space-between;
  gap: 0.5rem;
  font-size: 0.74rem;
}

.lp-insp-meta-row dt {
  color: var(--text-muted);
}

.lp-insp-meta-row dd {
  margin: 0;
  font-weight: 540;
  color: var(--text-primary);
  text-align: right;
}

.lp-insp-foot {
  padding-top: 0.6rem;
  border-top: 1px solid var(--border-subtle);
  font-size: 0.72rem;
  line-height: 1.5;
  color: var(--text-muted);
}

/* SECTIONS */
.lp-section {
  padding: clamp(3rem, 6vw, 4.5rem) 0;
}

.lp-section-subtle {
  border-top: 1px solid var(--border-subtle);
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-section-head {
  max-width: 40rem;
  margin-bottom: 2rem;
}

.lp-section-kicker {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 620;
  color: var(--accent);
}

.lp-section-head h2 {
  margin-top: 0.4rem;
  font-size: clamp(1.45rem, 2.8vw, 2rem);
  font-weight: 680;
  letter-spacing: -0.028em;
  line-height: 1.24;
}

.lp-section-head p {
  margin-top: 0.55rem;
  font-size: 0.92rem;
  line-height: 1.65;
  color: var(--text-secondary);
}

/* ASYMMETRIC BENTO GRID */
.lp-bento-grid {
  display: grid;
  grid-template-columns: repeat(12, minmax(0, 1fr));
  gap: 1rem;
}

.lp-bento-wide-left { grid-column: span 7; }
.lp-bento-narrow-right { grid-column: span 5; }
.lp-bento-narrow-left { grid-column: span 5; }
.lp-bento-wide-right { grid-column: span 7; }

.lp-bento-card {
  display: flex;
  flex-direction: column;
  padding: 1.35rem 1.4rem;
  border-radius: 14px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  transition: border-color 0.16s ease;
}

.lp-bento-card:hover {
  border-color: var(--border-strong);
}

.lp-bento-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 0.85rem;
}

.lp-bento-icon {
  display: grid;
  place-items: center;
  width: 2.1rem;
  height: 2.1rem;
  border-radius: 9px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  color: var(--accent);
}

.lp-bento-badge {
  padding: 0.15rem 0.5rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.68rem;
  color: var(--text-muted);
}

.lp-bento-card h3 {
  font-size: 1.02rem;
  font-weight: 640;
  letter-spacing: -0.018em;
}

.lp-bento-card > p {
  margin-top: 0.4rem;
  font-size: 0.84rem;
  line-height: 1.62;
  color: var(--text-secondary);
}

.lp-bento-card code {
  padding: 0.08rem 0.35rem;
  border-radius: 4px;
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
}

/* BENTO VISUALS */
.lp-visual-capture {
  margin-top: auto;
  padding-top: 1.15rem;
  display: grid;
  gap: 0.7rem;
}

.lp-kbd-row {
  display: flex;
  align-items: center;
  gap: 0.35rem;
}

.lp-kbd {
  display: inline-grid;
  place-items: center;
  min-width: 1.85rem;
  height: 1.85rem;
  padding: 0 0.5rem;
  border-radius: 7px;
  border: 1px solid var(--border-strong);
  border-bottom-width: 3px;
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 600;
  color: var(--text-primary);
}

.lp-kbd-space {
  padding-inline: 0.9rem;
}

.lp-capture-box {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.65rem 0.85rem;
  border-radius: 10px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface-subtle);
  font-size: 0.8rem;
}

.lp-capture-text {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-primary);
}

.lp-capture-enter {
  padding: 0.14rem 0.45rem;
  border-radius: 5px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 0.7rem;
  font-weight: 600;
  flex-shrink: 0;
}

.lp-visual-tree {
  margin-top: auto;
  padding-top: 1rem;
  display: grid;
  gap: 0.38rem;
}

.lp-vtree-row {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  padding: 0.42rem 0.6rem;
  border-radius: 7px;
  background: var(--bg-surface-subtle);
  font-size: 0.76rem;
  color: var(--text-secondary);
}

.lp-vtree-indent {
  margin-left: 1rem;
}

.lp-pulse-dot {
  width: 0.5rem;
  height: 0.5rem;
  border-radius: 999px;
  background: var(--dot-color);
  box-shadow: 0 0 0 4px color-mix(in srgb, var(--dot-color) 22%, transparent);
}

.lp-visual-mastery {
  margin-top: auto;
  padding-top: 1.2rem;
  display: grid;
  gap: 0.6rem;
}

.lp-mastery-bar {
  display: flex;
  height: 0.65rem;
  border-radius: 999px;
  overflow: hidden;
  gap: 2px;
  background: var(--bg-surface-subtle);
}

.lp-mastery-seg { height: 100%; border-radius: 999px; }
.lp-m-solid { background: var(--status-green); }
.lp-m-fuzzy { background: var(--status-yellow); }
.lp-m-revisit { background: var(--status-purple); }

.lp-mastery-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.72rem;
  color: var(--text-secondary);
}

.lp-mastery-legend span {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
}

.lp-mastery-legend i {
  width: 0.45rem;
  height: 0.45rem;
  border-radius: 999px;
  display: inline-block;
}

.lp-visual-mcp {
  margin-top: auto;
  padding-top: 1.15rem;
  display: grid;
  grid-template-columns: auto minmax(90px, 1fr) auto;
  align-items: center;
  gap: 0.75rem;
}

.lp-mcp-node {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  padding: 0.55rem 0.78rem;
  border-radius: 9px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface-subtle);
  font-size: 0.76rem;
  font-weight: 560;
  color: var(--text-primary);
}

.lp-mcp-wire {
  display: grid;
  gap: 0.3rem;
  text-align: center;
}

.lp-mcp-wire-label {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.66rem;
  color: var(--text-muted);
}

.lp-mcp-wire-track {
  position: relative;
  height: 3px;
  border-radius: 999px;
  background: var(--border-strong);
  overflow: hidden;
}

.lp-mcp-pulse {
  position: absolute;
  inset: 0;
  width: 40%;
  border-radius: 999px;
  background: var(--accent);
  animation: lp-pulse-slide 2.4s ease-in-out infinite;
}

@keyframes lp-pulse-slide {
  0% { transform: translateX(-100%); }
  100% { transform: translateX(300%); }
}

/* MCP SECTION */
.lp-mcp-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: clamp(1.5rem, 4vw, 3rem);
  align-items: center;
}

.lp-mcp-copy h2 {
  margin-top: 0.4rem;
  font-size: clamp(1.4rem, 2.6vw, 1.9rem);
  font-weight: 680;
  letter-spacing: -0.025em;
}

.lp-mcp-copy p {
  margin-top: 0.75rem;
  font-size: 0.9rem;
  line-height: 1.68;
  color: var(--text-secondary);
}

.lp-mcp-copy code {
  padding: 0.08rem 0.35rem;
  border-radius: 5px;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
}

.lp-mcp-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem;
  margin-top: 1.35rem;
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
  gap: 0.5rem;
  padding: 0.6rem 0.9rem;
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.lp-copy-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.32rem;
  padding: 0.25rem 0.55rem;
  border-radius: 6px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 0.74rem;
  cursor: pointer;
}

.lp-copy-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.lp-code-pre {
  margin: 0;
  padding: 1rem;
  overflow-x: auto;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
  line-height: 1.6;
  color: var(--text-primary);
}

/* SECURITY */
.lp-sec-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.9rem;
}

.lp-sec-item {
  display: flex;
  gap: 0.75rem;
  padding: 1.05rem 1.15rem;
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.lp-sec-item h3 {
  font-size: 0.9rem;
  font-weight: 630;
}

.lp-sec-item p {
  margin-top: 0.3rem;
  font-size: 0.81rem;
  line-height: 1.58;
  color: var(--text-secondary);
}

/* BOTTOM CTA */
.lp-cta-section {
  padding: 0 0 clamp(3rem, 6vw, 4.5rem);
}

.lp-cta-box {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1.25rem;
  padding: clamp(1.5rem, 3.5vw, 2.25rem);
  border-radius: 16px;
  border: 1px solid color-mix(in srgb, var(--accent) 32%, var(--border-subtle));
  background:
    radial-gradient(ellipse 60% 100% at 100% 0%, color-mix(in srgb, var(--accent) 12%, transparent), transparent 70%),
    var(--bg-surface);
}

.lp-cta-box h2 {
  font-size: clamp(1.2rem, 2.3vw, 1.5rem);
  font-weight: 680;
  letter-spacing: -0.02em;
}

.lp-cta-box p {
  margin-top: 0.35rem;
  font-size: 0.87rem;
  color: var(--text-secondary);
}

.lp-cta-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 0.65rem;
}

/* FOOTER */
.lp-footer {
  border-top: 1px solid var(--border-subtle);
  padding: 2rem 0;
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
  font-size: 0.8rem;
  color: var(--text-secondary);
  text-decoration: none;
}

.lp-footer-links a:hover {
  color: var(--text-primary);
}

@media (max-width: 980px) {
  .lp-app-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .lp-mini-sidebar,
  .lp-mini-main {
    border-right: 0;
    border-bottom: 1px solid var(--border-subtle);
  }
  .lp-bento-wide-left,
  .lp-bento-narrow-right,
  .lp-bento-narrow-left,
  .lp-bento-wide-right {
    grid-column: span 12;
  }
  .lp-mcp-grid,
  .lp-sec-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 760px) {
  .lp-nav-links {
    display: none;
  }
  .lp-visual-mcp {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
