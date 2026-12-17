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
  { label: 'AI & MCP', href: '#ai-mcp' },
  { label: '安全架构', href: '#security' },
  { label: '开发者文档', to: '/docs' },
]

type PreviewStageId = 'inbox' | 'tree' | 'cycles' | 'feynman' | 'mcp'

interface PreviewStage {
  id: PreviewStageId
  step: string
  label: string
  badge: string
  dotColor: string
  sidebarActive: string
  breadcrumb: string[]
  headline: string
  summary: string
  items: Array<{
    code: string
    title: string
    tag: string
    meta: string
    dotColor: string
    active?: boolean
  }>
  inspector: {
    kind: string
    title: string
    badge: string
    badgeColor: string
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
    dotColor: 'var(--p-muted)',
    sidebarActive: 'inbox',
    breadcrumb: ['WORKBENCH', 'INBOX'],
    headline: '灵感 0 阻力入箱，不打断阅读与编码心流',
    summary: '浏览器按 C 键或桌面端全局呼出悬浮输入框，先把想法安全接住，稍后再从容归入知识树。',
    items: [
      {
        code: 'INB-14',
        title: '精读 Raft 论文 §5.4 领导人完备性证明',
        tag: '高优',
        meta: '刚刚 · 桌面端捕获',
        dotColor: 'var(--p-status-info)',
        active: true,
      },
      {
        code: 'INB-13',
        title: '整理 PostgreSQL MVCC 与 Vacuum 笔记',
        tag: '待归类',
        meta: '12 分钟前',
        dotColor: 'var(--p-muted)',
      },
      {
        code: 'INB-12',
        title: '对比 HTTP/3 QUIC 0-RTT 重放防护边界',
        tag: '论文片段',
        meta: '今天 09:40',
        dotColor: 'var(--p-status-warn)',
      },
    ],
    inspector: {
      kind: 'QUICK TRIAGE',
      title: '精读 Raft 论文 §5.4 领导人完备性证明',
      badge: '待归位',
      badgeColor: 'var(--p-muted)',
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
    dotColor: 'var(--p-status-info)',
    sidebarActive: 'tree-consensus',
    breadcrumb: ['KNOWLEDGE TREE', '分布式系统', '共识协议'],
    headline: '无限层级知识板块 + 五色进度自动聚合',
    summary: '将零散任务沉淀到长期学科骨架中，父节点自动向上汇总子树状态，全局进度一眼看穿。',
    items: [
      {
        code: 'SYS-14',
        title: '实现 Raft Leader Election 与心跳超时',
        tag: '进行中',
        meta: '6.824 Lab 2A',
        dotColor: 'var(--p-status-info)',
        active: true,
      },
      {
        code: 'SYS-09',
        title: '梳理 LSM-Tree Compaction 写放大权衡',
        tag: '待复核',
        meta: '含 2 条双向链接',
        dotColor: 'var(--p-status-warn)',
      },
      {
        code: 'SYS-03',
        title: 'TCP BBR 拥塞控制状态机推导',
        tag: '已完成',
        meta: '绿灯收敛',
        dotColor: 'var(--p-status-ok)',
      },
    ],
    inspector: {
      kind: 'NODE AGGREGATION',
      title: '分布式系统 / 共识协议',
      badge: '进行中 · 蓝灯',
      badgeColor: 'var(--p-status-info)',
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
    badge: 'CYCLES',
    dotColor: 'var(--p-status-purple)',
    sidebarActive: 'planning',
    breadcrumb: ['PLANNING', 'W48 · 数据库内核攻坚'],
    headline: '按学习周期从容推进，告别机械打卡焦虑',
    summary: '横向组织两周周期与关键里程碑，绝不打乱任务原有知识板块归属，未完成项支持一键顺延。',
    items: [
      {
        code: 'CYC-48',
        title: 'W48 · 数据库内核与共识攻坚',
        tag: '活跃周期',
        meta: '6 / 8 已完成 (75%)',
        dotColor: 'var(--p-status-info)',
        active: true,
      },
      {
        code: 'MLS-04',
        title: '里程碑：独立通过 MIT 6.824 Lab 2B 全部单测',
        tag: '12月20日',
        meta: '关联 5 项任务',
        dotColor: 'var(--p-status-purple)',
      },
      {
        code: 'CYC-47',
        title: 'W47 · 存储引擎与索引结构',
        tag: '已归档',
        meta: '100% 达成',
        dotColor: 'var(--p-status-ok)',
      },
    ],
    inspector: {
      kind: 'CYCLE PROGRESS',
      title: 'W48 · 数据库内核与共识攻坚',
      badge: '剩余 3 天',
      badgeColor: 'var(--p-status-purple)',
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
    badge: 'REVIEW',
    dotColor: 'var(--p-status-ok)',
    sidebarActive: 'feynman',
    breadcrumb: ['DISTRIBUTED', '共识协议', 'FEYNMAN'],
    headline: '用自己的话讲清楚，才是真正掌握',
    summary: '独立 Markdown 复述记录与 Solid / Fuzzy / Revisit 掌握度自评，绝不污染或重置任务完成状态。',
    items: [
      {
        code: 'REV-21',
        title: '为什么 Raft 不能直接提交前任任期的日志条目？',
        tag: 'Solid',
        meta: '下次复习 +14 天',
        dotColor: 'var(--p-status-ok)',
        active: true,
      },
      {
        code: 'REV-19',
        title: 'B+Tree 并发 Latch Crabbing 如何避免死锁？',
        tag: 'Fuzzy',
        meta: '3 天后复盘',
        dotColor: 'var(--p-status-warn)',
      },
      {
        code: 'REV-15',
        title: 'Write-Ahead Log 崩溃恢复的 Redo / Undo 顺序',
        tag: 'Revisit',
        meta: '今日到期温习',
        dotColor: 'var(--p-status-purple)',
      },
    ],
    inspector: {
      kind: 'FEYNMAN RECORD',
      title: 'Figure 8 日志提交安全性推演',
      badge: 'Solid · 已掌握',
      badgeColor: 'var(--p-status-ok)',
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
    dotColor: 'var(--p-text)',
    sidebarActive: 'mcp',
    breadcrumb: ['SETTINGS', 'AI CONNECTIONS', 'REALTIME SSE'],
    headline: 'AI Agent 原生协作，工作台毫秒级实时同步',
    summary: '在 Claude Code、Cursor 或 Codex 中直接读写你的知识树与复述记录，写入后浏览器零刷新生效。',
    items: [
      {
        code: 'MCP',
        title: 'capture_inbox("整理 Raft Snapshot 安装边界")',
        tag: '200 OK',
        meta: 'Claude Code · 18ms',
        dotColor: 'var(--p-status-info)',
        active: true,
      },
      {
        code: 'MCP',
        title: 'record_learning_review(outcome="solid")',
        tag: '已写入',
        meta: 'Cursor Agent',
        dotColor: 'var(--p-status-ok)',
      },
      {
        code: 'SSE',
        title: 'workspace_changed · 浏览器工作台已自动刷新',
        tag: '实时同步',
        meta: 'AI 已同步更新',
        dotColor: 'var(--p-status-purple)',
      },
    ],
    inspector: {
      kind: 'MCP SYNC INSPECTOR',
      title: 'AI 已同步更新',
      badge: 'SSE ONLINE',
      badgeColor: 'var(--p-status-ok)',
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
  { id: 'inbox', label: '收件箱', count: '03', dotColor: 'var(--p-muted)' },
  { id: 'planning', label: '规划与复习', count: 'W48', dotColor: 'var(--p-status-purple)' },
  { id: 'tree-consensus', label: '分布式 / 共识协议', count: '7/12', dotColor: 'var(--p-status-info)' },
  { id: 'feynman', label: '费曼复述库', count: 'Solid', dotColor: 'var(--p-status-ok)' },
  { id: 'mcp', label: 'AI MCP 同步', count: 'LIVE', dotColor: 'var(--p-text)' },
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
  <div
    ref="root"
    class="portal-shell"
    :data-portal-theme="portalTheme"
    :class="{ 'is-motion-idle': motionIdle }"
  >
    <div class="atmosphere" aria-hidden="true" />

    <PortalTopBar
      subtitle="PERSONAL LEARNING OS"
      scrolled-subtitle="CAPTURE · GRAPH · CYCLES · MCP"
      :nav-links="topbarLinks"
    />

    <main class="lp-main">
      <!-- HERO & INTERACTIVE STAGE -->
      <section id="stage" class="portal-layout lp-hero">
        <div class="lp-hero-head">
          <StatusBadge label="V3.2 · 0ms 首帧直出 · 原生 MCP 实时同步" tone="ok" />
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

        <!-- 5-STAGE PILLS -->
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
            class="portal-pill"
            :class="{ 'is-active': stage.id === activeStageId }"
            :aria-selected="stage.id === activeStageId"
            @click="activeStageId = stage.id"
          >
            <span class="lp-stage-step">{{ stage.step }}</span>
            <span class="lp-dot" :style="{ backgroundColor: stage.dotColor }" aria-hidden="true" />
            <span>{{ stage.label }}</span>
          </button>
        </div>

        <!-- BRUSHED METAL 3-COLUMN INTERACTIVE WORKBENCH STAGE -->
        <div class="portal-stage-surface lp-stage-frame" aria-label="Learning OS 三栏工作台交互预览">
          <div class="lp-window-bar">
            <div class="lp-traffic-lights" aria-hidden="true">
              <span /><span /><span />
            </div>
            <div class="lp-window-breadcrumb">
              <template v-for="(crumb, idx) in activeStage.breadcrumb" :key="crumb">
                <ChevronRight v-if="idx > 0" class="size-3 opacity-45" />
                <span :class="{ 'is-current': idx === activeStage.breadcrumb.length - 1 }">{{ crumb }}</span>
              </template>
            </div>
            <span class="portal-micro lp-window-badge">{{ activeStage.badge }}</span>
          </div>

          <div class="lp-stage-grid">
            <!-- LEFT MINI SIDEBAR -->
            <aside class="lp-mini-sidebar" aria-label="微缩知识树侧栏">
              <div class="lp-mini-ws">
                <span class="lp-mini-ws-mark">L</span>
                <div class="min-w-0">
                  <div class="truncate text-xs font-semibold">计算机科学主空间</div>
                  <div class="portal-micro text-[9px]!">REALTIME · ONLINE</div>
                </div>
              </div>
              <div class="portal-micro px-1.5">WORKBENCH / TREE</div>
              <ul class="lp-mini-nav">
                <li v-for="node in sidebarNodes" :key="node.id">
                  <button
                    type="button"
                    class="lp-mini-nav-item"
                    :class="{ 'is-active': activeStage.sidebarActive === node.id }"
                    @click="activeStageId = node.id === 'inbox' ? 'inbox' : node.id === 'planning' ? 'cycles' : node.id === 'feynman' ? 'feynman' : node.id === 'mcp' ? 'mcp' : 'tree'"
                  >
                    <span class="lp-dot" :style="{ backgroundColor: node.dotColor }" aria-hidden="true" />
                    <span class="truncate">{{ node.label }}</span>
                    <span class="lp-mini-count">{{ node.count }}</span>
                  </button>
                </li>
              </ul>
            </aside>

            <!-- CENTER MAIN LIST -->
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
                  <span class="lp-dot" :style="{ backgroundColor: item.dotColor }" aria-hidden="true" />
                  <span class="lp-mini-code">{{ item.code }}</span>
                  <span class="lp-mini-title">{{ item.title }}</span>
                  <span class="lp-mini-tag">{{ item.tag }}</span>
                  <span class="lp-mini-meta">{{ item.meta }}</span>
                </li>
              </ul>
            </div>

            <!-- RIGHT INSPECTOR -->
            <aside class="lp-mini-inspector" aria-label="右侧详情检查器">
              <div class="portal-micro">{{ activeStage.inspector.kind }}</div>
              <div class="lp-insp-head">
                <h3>{{ activeStage.inspector.title }}</h3>
                <span class="lp-insp-pill" :style="{ color: activeStage.inspector.badgeColor }">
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
            <span class="portal-micro">STREAMABLE HTTP · 25 SCOPED TOOLS</span>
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
            <div class="lp-code-head">
              <span class="portal-micro">mcp.json · AUTO ORIGIN</span>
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

.lp-stage-bar {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin: 36px auto 16px;
}

.lp-stage-step {
  font-family: var(--p-mono);
  font-size: 10px;
  opacity: 0.65;
}

.lp-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

/* 3-COLUMN INDUSTRIAL STAGE */
.lp-window-bar {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 12px 18px;
  border-bottom: 1px solid var(--p-line);
  background: var(--p-glass);
}

.lp-traffic-lights {
  display: inline-flex;
  gap: 6px;
}

.lp-traffic-lights span {
  width: 9px;
  height: 9px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-glass-hover);
}

.lp-window-breadcrumb {
  display: flex;
  align-items: center;
  gap: 6px;
  font-family: var(--p-mono);
  font-size: 10px;
  letter-spacing: 0.08em;
  color: var(--p-muted);
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
}

.lp-window-breadcrumb .is-current {
  color: var(--p-text);
  font-weight: 600;
}

.lp-window-badge {
  margin-left: auto;
  padding: 2px 8px;
  border-radius: 6px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  color: var(--p-text);
}

.lp-stage-grid {
  display: grid;
  grid-template-columns: 210px minmax(0, 1.35fr) minmax(245px, 0.9fr);
  min-height: 324px;
  background: var(--p-surface);
}

.lp-mini-sidebar {
  padding: 16px 12px;
  border-right: 1px solid var(--p-line);
  background: var(--p-bg);
  display: grid;
  align-content: start;
  gap: 12px;
}

.lp-mini-ws {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 6px;
}

.lp-mini-ws-mark {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 7px;
  background: var(--p-button);
  color: var(--p-button-text);
  font-family: var(--p-mono);
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
}

.lp-mini-nav {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 4px;
}

.lp-mini-nav-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 8px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--p-muted);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
  transition: background 0.16s, color 0.16s, border-color 0.16s;
}

.lp-mini-nav-item:hover {
  background: var(--p-glass-hover);
  color: var(--p-text);
}

.lp-mini-nav-item.is-active {
  background: var(--p-surface-elevated);
  border-color: var(--p-line-strong);
  color: var(--p-text);
  font-weight: 550;
  box-shadow: var(--p-inset);
}

.lp-mini-count {
  margin-left: auto;
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-faint);
}

.lp-mini-main {
  padding: 18px 20px;
  border-right: 1px solid var(--p-line);
  display: grid;
  align-content: start;
  gap: 14px;
}

.lp-mini-main-head h2 {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.015em;
  color: var(--p-text);
}

.lp-mini-main-head p {
  margin-top: 5px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--p-muted);
}

.lp-mini-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.lp-mini-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--p-line);
  background: var(--p-glass);
  font-size: 12.5px;
}

.lp-mini-row.is-highlighted {
  border-color: var(--p-line-strong);
  background: var(--p-surface-elevated);
  box-shadow: var(--p-inset);
}

.lp-mini-code {
  font-family: var(--p-mono);
  font-size: 11px;
  color: var(--p-faint);
  flex-shrink: 0;
}

.lp-mini-title {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 520;
  color: var(--p-text);
}

.lp-mini-tag {
  padding: 2px 7px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-size: 10.5px;
  color: var(--p-muted);
  flex-shrink: 0;
}

.lp-mini-meta {
  font-size: 11px;
  color: var(--p-faint);
  flex-shrink: 0;
}

.lp-mini-inspector {
  padding: 18px;
  background: var(--p-surface-elevated);
  display: grid;
  align-content: start;
  gap: 12px;
}

.lp-insp-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.lp-insp-head h3 {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--p-text);
}

.lp-insp-pill {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  font-family: var(--p-mono);
  font-size: 10px;
}

.lp-insp-excerpt {
  font-size: 12px;
  line-height: 1.65;
  color: var(--p-muted);
}

.lp-insp-meta {
  display: grid;
  gap: 7px;
  padding-top: 10px;
  border-top: 1px solid var(--p-line);
}

.lp-insp-meta-row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11.5px;
}

.lp-insp-meta-row dt {
  color: var(--p-faint);
}

.lp-insp-meta-row dd {
  margin: 0;
  color: var(--p-text);
  font-weight: 500;
  text-align: right;
}

.lp-insp-foot {
  padding-top: 10px;
  border-top: 1px solid var(--p-line);
  font-size: 11px;
  line-height: 1.55;
  color: var(--p-faint);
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

.lp-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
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
  .lp-stage-grid,
  .lp-mcp-grid,
  .lp-sec-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .lp-mini-sidebar,
  .lp-mini-main {
    border-right: 0;
    border-bottom: 1px solid var(--p-line);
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
