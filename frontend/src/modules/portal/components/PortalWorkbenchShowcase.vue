<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowRight,
  BookOpenCheck,
  CalendarRange,
  Check,
  ChevronDown,
  ChevronRight,
  CornerDownLeft,
  Cpu,
  FolderTree,
  Inbox,
  LayoutDashboard,
  ListChecks,
  Lock,
  PanelLeft,
  Play,
  Plus,
  RotateCcw,
  Search,
  Sparkles,
  Terminal,
  Zap,
} from 'lucide-vue-next'

export type PreviewStageId = 'inbox' | 'tree' | 'cycles' | 'feynman' | 'mcp'

interface StageTab {
  id: PreviewStageId
  step: string
  label: string
  badge: string
  dotColor: string
}

const stageTabs: StageTab[] = [
  { id: 'inbox', step: '01', label: '全局捕获', badge: 'C / ⌘⇧Space', dotColor: 'var(--p-muted)' },
  { id: 'tree', step: '02', label: '知识树 & 图谱', badge: '五色状态聚合', dotColor: 'var(--p-status-info)' },
  { id: 'cycles', step: '03', label: '周期里程碑', badge: 'CYCLES', dotColor: 'var(--p-status-purple)' },
  { id: 'feynman', step: '04', label: '费曼复述', badge: 'REVIEW', dotColor: 'var(--p-status-ok)' },
  { id: 'mcp', step: '05', label: 'AI MCP 联动', badge: 'MCP + SSE', dotColor: 'var(--p-text)' },
]

const activeStageId = ref<PreviewStageId>('tree')
const sidebarCollapsed = ref(false)
const distributedExpanded = ref(true)
const dbKernelExpanded = ref(false)

const activeStageIndex = computed(() =>
  Math.max(0, stageTabs.findIndex((s) => s.id === activeStageId.value)),
)

function handleStageKeydown(event: KeyboardEvent) {
  if (event.key !== 'ArrowRight' && event.key !== 'ArrowLeft') return
  event.preventDefault()
  const delta = event.key === 'ArrowRight' ? 1 : -1
  const nextIndex = (activeStageIndex.value + delta + stageTabs.length) % stageTabs.length
  activeStageId.value = stageTabs[nextIndex]!.id
}

// =========================================================================
// STAGE 01: INBOX & QUICK CAPTURE
// =========================================================================
interface DemoInboxItem {
  id: string
  code: string
  title: string
  source: string
  time: string
  targetNode: string
  dotColor: string
}

const INITIAL_INBOX_ITEMS: DemoInboxItem[] = [
  {
    id: 'inb-14',
    code: 'INB-14',
    title: '精读 Raft 论文 §5.4 领导人完备性反证法推导',
    source: 'Desktop ⌘⇧Space',
    time: '刚刚',
    targetNode: '共识协议',
    dotColor: 'var(--p-status-info)',
  },
  {
    id: 'inb-13',
    code: 'INB-13',
    title: '整理 PostgreSQL MVCC 与 Vacuum Freeze 触发阈值',
    source: 'Web · C 键',
    time: '12 分钟前',
    targetNode: '存储引擎',
    dotColor: 'var(--p-status-warn)',
  },
  {
    id: 'inb-12',
    code: 'INB-12',
    title: '对比 HTTP/3 QUIC 0-RTT 重放防护与 TLS 1.3 会话票据',
    source: 'Desktop ⌘⇧Space',
    time: '今天 09:40',
    targetNode: '网络与拥塞',
    dotColor: 'var(--p-status-purple)',
  },
]

const inboxItems = ref<DemoInboxItem[]>(INITIAL_INBOX_ITEMS.map((item) => ({ ...item })))
const captureDraft = ref('')
const inboxNextNumber = ref(15)
const inboxFeedback = ref('')

function submitQuickCapture() {
  const trimmed = captureDraft.value.trim()
  if (!trimmed) return
  const num = inboxNextNumber.value++
  inboxItems.value = [
    {
      id: `inb-${num}`,
      code: `INB-${num}`,
      title: trimmed,
      source: 'QuickCapture ↵',
      time: '刚刚',
      targetNode: '共识协议',
      dotColor: 'var(--p-status-ok)',
    },
    ...inboxItems.value,
  ]
  captureDraft.value = ''
  inboxFeedback.value = `已入箱 INB-${num}`
}

function triageInboxItem(item: DemoInboxItem) {
  inboxItems.value = inboxItems.value.filter((entry) => entry.id !== item.id)
  inboxFeedback.value = `${item.code} 已归入「${item.targetNode}」`
}

function resetInboxDemo() {
  inboxItems.value = INITIAL_INBOX_ITEMS.map((item) => ({ ...item }))
  inboxFeedback.value = ''
}

// =========================================================================
// STAGE 02: KNOWLEDGE TREE & ENGINEERING DOT-MATRIX GRAPH
// =========================================================================
interface DemoGraphNode {
  id: string
  name: string
  short: string
  x: number
  y: number
  statusLabel: string
  ringColor: string
  done: number
  inProgress: number
  review: number
  todo: number
  backlog: number
  linkedIds: string[]
  tasks: Array<{ code: string; title: string; state: string; color: string }>
}

const demoGraphNodes: DemoGraphNode[] = [
  {
    id: 'distributed',
    name: '分布式系统',
    short: '分布式系统',
    x: 225,
    y: 52,
    statusLabel: '进行中 · 蓝灯',
    ringColor: 'var(--p-status-info)',
    done: 14,
    inProgress: 3,
    review: 2,
    todo: 2,
    backlog: 1,
    linkedIds: ['raft', 'wal', 'lsm'],
    tasks: [
      { code: 'SYS-01', title: '梳理时钟偏斜与 Lamport 逻辑时钟', state: '已完成', color: 'var(--p-status-ok)' },
      { code: 'SYS-14', title: 'Raft Leader Election 与心跳超时', state: '进行中', color: 'var(--p-status-info)' },
    ],
  },
  {
    id: 'raft',
    name: 'Raft 共识协议',
    short: 'Raft 共识',
    x: 112,
    y: 138,
    statusLabel: '进行中 · 蓝灯',
    ringColor: 'var(--p-status-info)',
    done: 7,
    inProgress: 2,
    review: 1,
    todo: 1,
    backlog: 1,
    linkedIds: ['wal', 'linearizability'],
    tasks: [
      { code: 'SYS-14', title: '实现 Raft Leader Election 与心跳超时', state: '进行中', color: 'var(--p-status-info)' },
      { code: 'SYS-16', title: '验证 Figure 8 前任任期日志提交安全', state: '待复核', color: 'var(--p-status-warn)' },
      { code: 'SYS-11', title: '心跳 RPC 与随机化选举超时调优', state: '已完成', color: 'var(--p-status-ok)' },
    ],
  },
  {
    id: 'wal',
    name: 'WAL 预写日志',
    short: 'WAL 预写日志',
    x: 235,
    y: 152,
    statusLabel: '已完成 · 绿灯',
    ringColor: 'var(--p-status-ok)',
    done: 6,
    inProgress: 0,
    review: 0,
    todo: 0,
    backlog: 0,
    linkedIds: ['raft', 'lsm'],
    tasks: [
      { code: 'WAL-04', title: 'ARIES 崩溃恢复 Analysis / Redo / Undo', state: '已完成', color: 'var(--p-status-ok)' },
      { code: 'WAL-06', title: 'fsync Group Commit 批量刷盘基准测试', state: '已完成', color: 'var(--p-status-ok)' },
    ],
  },
  {
    id: 'lsm',
    name: 'LSM-Tree 存储引擎',
    short: 'LSM-Tree',
    x: 356,
    y: 132,
    statusLabel: '待复核 · 黄灯',
    ringColor: 'var(--p-status-warn)',
    done: 4,
    inProgress: 0,
    review: 2,
    todo: 1,
    backlog: 0,
    linkedIds: ['wal', 'btree'],
    tasks: [
      { code: 'STO-09', title: 'Leveled Compaction 写放大与空间放大权衡', state: '待复核', color: 'var(--p-status-warn)' },
      { code: 'STO-05', title: 'Bloom Filter 误判率与内存配额计算', state: '已完成', color: 'var(--p-status-ok)' },
    ],
  },
  {
    id: 'linearizability',
    name: '线性一致性',
    short: '线性一致性',
    x: 112,
    y: 232,
    statusLabel: '待办 · 紫灯',
    ringColor: 'var(--p-status-purple)',
    done: 2,
    inProgress: 0,
    review: 0,
    todo: 3,
    backlog: 0,
    linkedIds: ['raft'],
    tasks: [
      { code: 'CON-02', title: 'ReadIndex 与 Lease Read 线性读优化', state: '待办', color: 'var(--p-status-purple)' },
      { code: 'CON-05', title: 'Porcupine 历史线性化自动检验', state: '待办', color: 'var(--p-status-purple)' },
    ],
  },
  {
    id: 'btree',
    name: 'B+Tree Latch',
    short: 'B+Tree Latch',
    x: 342,
    y: 230,
    statusLabel: '待复核 · 黄灯',
    ringColor: 'var(--p-status-warn)',
    done: 3,
    inProgress: 1,
    review: 1,
    todo: 1,
    backlog: 0,
    linkedIds: ['lsm', 'wal'],
    tasks: [
      { code: 'DB-08', title: 'Latch Crabbing 乐观锁耦合与死锁规避', state: '待复核', color: 'var(--p-status-warn)' },
      { code: 'DB-04', title: 'Buffer Pool LRU-K 替换策略实现', state: '已完成', color: 'var(--p-status-ok)' },
    ],
  },
]

const demoGraphEdges = [
  { from: 'distributed', to: 'raft', kind: 'hierarchy' as const },
  { from: 'distributed', to: 'wal', kind: 'hierarchy' as const },
  { from: 'distributed', to: 'lsm', kind: 'hierarchy' as const },
  { from: 'raft', to: 'linearizability', kind: 'hierarchy' as const },
  { from: 'raft', to: 'wal', kind: 'link' as const },
  { from: 'lsm', to: 'btree', kind: 'link' as const },
  { from: 'wal', to: 'btree', kind: 'link' as const },
]

const selectedGraphNodeId = ref<string>('raft')
const nodeById = computed(() => new Map(demoGraphNodes.map((n) => [n.id, n])))
const selectedGraphNode = computed(
  () => nodeById.value.get(selectedGraphNodeId.value) ?? demoGraphNodes[1]!,
)

function nodeTotal(node: DemoGraphNode) {
  return Math.max(1, node.done + node.inProgress + node.review + node.todo + node.backlog)
}

function nodeCompletionArc(node: DemoGraphNode) {
  const ratio = node.done / nodeTotal(node)
  const circumference = 2 * Math.PI * 19
  return `${(ratio * circumference).toFixed(1)} ${circumference.toFixed(1)}`
}

function selectGraphNode(id: string) {
  selectedGraphNodeId.value = id
  activeStageId.value = 'tree'
}

// =========================================================================
// STAGE 03: CYCLES & MILESTONES (INTERACTIVE COMPLETION)
// =========================================================================
interface DemoCycleTask {
  id: string
  code: string
  title: string
  nodeName: string
  done: boolean
}

const cycleTasks = ref<DemoCycleTask[]>([
  { id: 'ct-1', code: 'SYS-11', title: '心跳 RPC 与随机化选举超时调优', nodeName: '共识协议', done: true },
  { id: 'ct-2', code: 'SYS-12', title: 'AppendEntries 日志冲突快速回退', nodeName: '共识协议', done: true },
  { id: 'ct-3', code: 'WAL-04', title: 'ARIES 崩溃恢复 Redo / Undo 验证', nodeName: 'WAL 日志', done: true },
  { id: 'ct-4', code: 'STO-05', title: 'Bloom Filter 误判率基准压测', nodeName: '存储引擎', done: true },
  { id: 'ct-5', code: 'DB-04', title: 'Buffer Pool LRU-K 替换策略', nodeName: '数据库内核', done: true },
  { id: 'ct-6', code: 'SYS-13', title: '网络分区恢复后的 Term 步进', nodeName: '共识协议', done: true },
  { id: 'ct-7', code: 'SYS-14', title: '实现 Raft Leader Election 与 Figure 8 安全', nodeName: '共识协议', done: false },
  { id: 'ct-8', code: 'STO-09', title: '梳理 LSM-Tree Compaction 写放大权衡', nodeName: '存储引擎', done: false },
])
const rolloverScheduled = ref(false)

const cycleDoneCount = computed(() => cycleTasks.value.filter((t) => t.done).length)
const cycleTotalCount = computed(() => cycleTasks.value.length)
const cyclePercent = computed(() => Math.round((cycleDoneCount.value / cycleTotalCount.value) * 100))
const cycleRemainingCount = computed(() => cycleTotalCount.value - cycleDoneCount.value)

function toggleCycleTask(id: string) {
  cycleTasks.value = cycleTasks.value.map((task) =>
    task.id === id ? { ...task, done: !task.done } : task,
  )
}

// =========================================================================
// STAGE 04: TASK DETAIL DRAWER & FEYNMAN REVIEW
// =========================================================================
type MasteryLevel = 'solid' | 'fuzzy' | 'revisit'

const masteryConfigs: Record<
  MasteryLevel,
  { label: string; short: string; interval: string; nextDate: string; color: string; summary: string }
> = {
  solid: {
    label: 'Solid · 清晰掌握',
    short: 'Solid',
    interval: '+14d',
    nextDate: '2027-01-04',
    color: 'var(--p-status-ok)',
    summary: '已能独立完整写出反证法推导与 commitIndex 边界条件，排期 14 天后抽检。',
  },
  fuzzy: {
    label: 'Fuzzy · 部分模糊',
    short: 'Fuzzy',
    interval: '+3d',
    nextDate: '2026-12-24',
    color: 'var(--p-status-warn)',
    summary: '核心结论清晰，但 Figure 8(c)→(d) 覆盖路径仍需结合时序图再复推一遍。',
  },
  revisit: {
    label: 'Revisit · 需重推',
    short: 'Revisit',
    interval: '+1d',
    nextDate: '2026-12-22',
    color: 'var(--p-status-purple)',
    summary: '已标记明日优先重推，建议结合 6.824 TestFigure82C 日志回放验证。',
  },
}

const activeMastery = ref<MasteryLevel>('solid')
const activeMasteryConfig = computed(() => masteryConfigs[activeMastery.value])

const feynmanHistory = computed(() => [
  {
    date: '今天 10:18',
    outcome: activeMasteryConfig.value.short,
    color: activeMasteryConfig.value.color,
    note: `Figure 8 安全性推演 · 下次温习 ${activeMasteryConfig.value.nextDate}`,
  },
  {
    date: '3 天前',
    outcome: 'Fuzzy',
    color: 'var(--p-status-warn)',
    note: '初版复述遗漏了“仅间接提交前任任期日志”的反例构造',
  },
])

// =========================================================================
// STAGE 05: AI AGENT MCP REALTIME SYNC
// =========================================================================
interface McpSyncEntry {
  id: string
  code: string
  title: string
  source: string
  time: string
  isFresh?: boolean
}

const mcpRunCount = ref(0)
const mcpJustSynced = ref(false)
const mcpTerminalLogs = ref<Array<{ kind: 'cmd' | 'req' | 'res'; text: string }>>([
  { kind: 'cmd', text: '$ claude "把刚才推导的 Raft Snapshot 安装边界记入学习系统"' },
  { kind: 'req', text: '→ MCP tools/call capture_inbox({ title: "Raft Snapshot 安装边界", priority: "high" })' },
  { kind: 'res', text: '← 200 OK (18ms) · created INB-18 · broadcast workspace_changed' },
])
const mcpWorkbenchEntries = ref<McpSyncEntry[]>([
  {
    id: 'mcp-1',
    code: 'REV-21',
    title: 'Raft Figure 8 日志提交安全性反证法复述',
    source: 'MCP · Cursor',
    time: '14 分钟前',
  },
  {
    id: 'mcp-2',
    code: 'INB-18',
    title: 'Raft Snapshot 安装边界与 lastIncludedIndex 截断',
    source: 'MCP · Claude Code',
    time: '刚刚',
  },
])

function simulateMcpWrite() {
  mcpRunCount.value += 1
  const idx = mcpRunCount.value
  const latency = 14 + ((idx * 3) % 7)
  const samples = [
    {
      tool: 'record_learning_review',
      arg: 'outcome="solid", topic="InstallSnapshot RPC 幂等性"',
      code: `REV-${21 + idx}`,
      title: 'InstallSnapshot RPC 分片传输与状态机幂等性复述',
    },
    {
      tool: 'capture_inbox',
      arg: 'title="验证 Linearizable Read 的 ReadIndex 心跳确认"',
      code: `INB-${18 + idx}`,
      title: '验证 Linearizable Read 的 ReadIndex 心跳确认',
    },
  ]
  const pick = samples[(idx - 1) % samples.length]!
  mcpTerminalLogs.value = [
    ...mcpTerminalLogs.value.slice(-3),
    { kind: 'req', text: `→ MCP tools/call ${pick.tool}(${pick.arg})` },
    { kind: 'res', text: `← 200 OK (${latency}ms) · SSE workspace_changed pushed` },
  ]
  mcpWorkbenchEntries.value = [
    {
      id: `mcp-live-${idx}`,
      code: pick.code,
      title: pick.title,
      source: 'MCP · Claude Code',
      time: `刚刚 · ${latency}ms`,
      isFresh: true,
    },
    ...mcpWorkbenchEntries.value.map((e) => ({ ...e, isFresh: false })).slice(0, 3),
  ]
  mcpJustSynced.value = true
}

const currentBreadcrumb = computed<string[]>(() => {
  switch (activeStageId.value) {
    case 'inbox':
      return ['CS 主空间', '收件箱', `待分拣 ${inboxItems.value.length}`]
    case 'tree':
      return ['CS 主空间', '分布式系统', selectedGraphNode.value.short]
    case 'cycles':
      return ['CS 主空间', '规划与复习', 'W48 · 数据库内核攻坚']
    case 'feynman':
      return ['CS 主空间', '分布式系统', 'SYS-14 · 费曼复述']
    case 'mcp':
      return ['CS 主空间', '设置', 'AI 连接与 MCP']
  }
})
</script>

<template>
  <div class="pws-root">
    <!-- 5-STAGE PILLS -->
    <div
      class="pws-stage-bar"
      role="tablist"
      aria-label="学习闭环交互演示切换"
      @keydown="handleStageKeydown"
    >
      <button
        v-for="stage in stageTabs"
        :key="stage.id"
        type="button"
        role="tab"
        class="portal-pill"
        :class="{ 'is-active': stage.id === activeStageId }"
        :aria-selected="stage.id === activeStageId"
        @click="activeStageId = stage.id"
      >
        <span class="pws-stage-step">{{ stage.step }}</span>
        <span class="pws-dot" :style="{ backgroundColor: stage.dotColor }" aria-hidden="true" />
        <span>{{ stage.label }}</span>
      </button>
    </div>

    <!-- 1:1 INDUSTRIAL METAL WORKBENCH FRAME -->
    <div class="portal-stage-surface pws-frame" aria-label="Learning OS 真实微缩工作台交互预览">
      <!-- TOP APP CHROME -->
      <div class="pws-window-bar">
        <div class="pws-chrome-left">
          <div class="pws-traffic-lights" aria-hidden="true">
            <span /><span /><span />
          </div>
          <button
            type="button"
            class="pws-chrome-btn"
            :aria-label="sidebarCollapsed ? '展开演示侧栏' : '折叠演示侧栏'"
            :title="sidebarCollapsed ? '展开侧栏' : '折叠侧栏'"
            @click="sidebarCollapsed = !sidebarCollapsed"
          >
            <PanelLeft class="size-3.5" />
          </button>
          <div class="pws-breadcrumb">
            <template v-for="(crumb, idx) in currentBreadcrumb" :key="`${crumb}-${idx}`">
              <ChevronRight v-if="idx > 0" class="size-3 shrink-0 opacity-40" />
              <span :class="{ 'is-current': idx === currentBreadcrumb.length - 1 }">{{ crumb }}</span>
            </template>
          </div>
        </div>
        <div class="pws-chrome-right">
          <span class="pws-sse-pill">
            <i aria-hidden="true" />
            SSE · 已连接
          </span>
          <span class="pws-kbd-chip">⌘K</span>
        </div>
      </div>

      <!-- WORKBENCH SHELL -->
      <div class="pws-shell" :class="{ 'is-sidebar-collapsed': sidebarCollapsed }">
        <!-- REAL LEFT SIDEBAR -->
        <aside v-if="!sidebarCollapsed" class="pws-sidebar" aria-label="工作台侧栏导航">
          <div class="pws-ws-head">
            <div class="pws-ws-pill">
              <span class="pws-ws-mark">CS</span>
              <span class="truncate text-xs font-semibold">计算机科学主空间</span>
            </div>
            <button type="button" class="pws-mini-icon-btn" aria-label="搜索命令面板" @click="activeStageId = 'inbox'">
              <Search class="size-3" />
            </button>
            <button type="button" class="pws-mini-icon-btn" aria-label="快速新建" @click="activeStageId = 'inbox'">
              <Plus class="size-3" />
            </button>
          </div>

          <div class="pws-side-section">
            <button
              type="button"
              class="pws-nav-row"
              :class="{ 'is-active': activeStageId === 'inbox' }"
              @click="activeStageId = 'inbox'"
            >
              <Inbox class="size-3.5 shrink-0" />
              <span class="truncate">收件箱</span>
              <span class="pws-nav-badge">{{ inboxItems.length }}</span>
            </button>
            <button
              type="button"
              class="pws-nav-row"
              :class="{ 'is-active': activeStageId === 'feynman' }"
              @click="activeStageId = 'feynman'"
            >
              <ListChecks class="size-3.5 shrink-0" />
              <span class="truncate">我的任务 &amp; 复述</span>
              <span class="pws-nav-badge">SYS-14</span>
            </button>
            <button
              type="button"
              class="pws-nav-row"
              :class="{ 'is-active': activeStageId === 'cycles' }"
              @click="activeStageId = 'cycles'"
            >
              <CalendarRange class="size-3.5 shrink-0" />
              <span class="truncate">规划与复习</span>
              <span class="pws-nav-badge">{{ cyclePercent }}%</span>
            </button>
            <button
              type="button"
              class="pws-nav-row"
              :class="{ 'is-active': activeStageId === 'mcp' }"
              @click="activeStageId = 'mcp'"
            >
              <Cpu class="size-3.5 shrink-0" />
              <span class="truncate">AI 连接与 MCP</span>
              <span class="pws-nav-badge pws-badge-ok">LIVE</span>
            </button>
          </div>

          <div class="pws-tree-section">
            <div class="portal-micro pws-tree-title">
              <LayoutDashboard class="size-3" /> 知识板块树
            </div>
            <div class="pws-tree-group">
              <button
                type="button"
                class="pws-tree-row"
                :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'distributed' }"
                @click="distributedExpanded = !distributedExpanded; selectGraphNode('distributed')"
              >
                <ChevronDown v-if="distributedExpanded" class="size-3 shrink-0 opacity-60" />
                <ChevronRight v-else class="size-3 shrink-0 opacity-60" />
                <span class="pws-dot" style="background: var(--p-status-info)" />
                <span class="truncate font-medium">分布式系统</span>
              </button>
              <div v-if="distributedExpanded" class="pws-tree-children">
                <button
                  type="button"
                  class="pws-tree-row"
                  :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'raft' }"
                  @click="selectGraphNode('raft')"
                >
                  <span class="pws-dot" style="background: var(--p-status-info)" />
                  <span class="truncate">共识协议 (Raft)</span>
                  <span class="pws-mini-bar" aria-hidden="true"><i style="width: 68%; background: var(--p-status-info)" /></span>
                </button>
                <button
                  type="button"
                  class="pws-tree-row"
                  :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'lsm' }"
                  @click="selectGraphNode('lsm')"
                >
                  <span class="pws-dot" style="background: var(--p-status-warn)" />
                  <span class="truncate">存储引擎 (LSM)</span>
                  <span class="pws-mini-bar" aria-hidden="true"><i style="width: 57%; background: var(--p-status-warn)" /></span>
                </button>
                <button
                  type="button"
                  class="pws-tree-row"
                  :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'wal' }"
                  @click="selectGraphNode('wal')"
                >
                  <span class="pws-dot" style="background: var(--p-status-ok)" />
                  <span class="truncate">WAL 预写日志</span>
                  <span class="pws-mini-bar" aria-hidden="true"><i style="width: 100%; background: var(--p-status-ok)" /></span>
                </button>
              </div>

              <button
                type="button"
                class="pws-tree-row"
                :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'btree' }"
                @click="dbKernelExpanded = !dbKernelExpanded; selectGraphNode('btree')"
              >
                <ChevronDown v-if="dbKernelExpanded" class="size-3 shrink-0 opacity-60" />
                <ChevronRight v-else class="size-3 shrink-0 opacity-60" />
                <span class="pws-dot" style="background: var(--p-status-warn)" />
                <span class="truncate font-medium">数据库内核</span>
              </button>
              <div v-if="dbKernelExpanded" class="pws-tree-children">
                <button
                  type="button"
                  class="pws-tree-row"
                  :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'btree' }"
                  @click="selectGraphNode('btree')"
                >
                  <span class="pws-dot" style="background: var(--p-status-warn)" />
                  <span class="truncate">B+Tree Latch</span>
                </button>
                <button
                  type="button"
                  class="pws-tree-row"
                  :class="{ 'is-active': activeStageId === 'tree' && selectedGraphNodeId === 'linearizability' }"
                  @click="selectGraphNode('linearizability')"
                >
                  <span class="pws-dot" style="background: var(--p-status-purple)" />
                  <span class="truncate">线性一致性</span>
                </button>
              </div>
            </div>
          </div>

          <!-- REAL SIDEBAR ACCOUNT FOOTER -->
          <div class="pws-account-footer">
            <span class="pws-avatar" aria-hidden="true">A</span>
            <div class="min-w-0 flex-1">
              <div class="truncate text-[11.5px] font-semibold">Admin</div>
              <div class="flex items-center gap-1 text-[10px] text-[var(--p-faint)]">
                <span class="pws-online-dot" aria-hidden="true" /> 在线 · JWT
              </div>
            </div>
          </div>
        </aside>

        <!-- STAGE 01: INBOX + FLOATING QUICK CAPTURE -->
        <section v-if="activeStageId === 'inbox'" class="pws-stage-body pws-inbox-view" aria-label="全局捕获与收件箱分拣演示">
          <!-- Floating Quick Capture Card -->
          <form class="pws-capture-modal" @submit.prevent="submitQuickCapture">
            <div class="pws-capture-modal-head">
              <span class="portal-micro">QUICK CAPTURE · ⌘⇧SPACE</span>
              <span class="text-[11px] text-[var(--p-faint)]">直接输入并回车，体验 0 阻力入箱</span>
            </div>
            <div class="pws-capture-input-row">
              <span class="pws-dot" style="background: var(--p-status-ok)" aria-hidden="true" />
              <input
                v-model="captureDraft"
                type="text"
                class="pws-capture-input"
                placeholder="例如：推导 Paxos Prepare/Promise 阶段多数派交集性质…"
                aria-label="快速捕获演示输入框"
              />
              <button type="submit" class="pws-capture-submit">
                入箱 <CornerDownLeft class="size-3" />
              </button>
            </div>
          </form>

          <div class="pws-inbox-header">
            <div class="flex items-center gap-2">
              <Inbox class="size-4 text-[var(--p-muted)]" />
              <h2>收件箱待分拣</h2>
              <span class="pws-count-chip">{{ inboxItems.length }} 项</span>
            </div>
            <span v-if="inboxFeedback" class="pws-feedback-pill" role="status">{{ inboxFeedback }}</span>
          </div>

          <ul v-if="inboxItems.length" class="pws-inbox-list">
            <li v-for="item in inboxItems" :key="item.id" class="pws-inbox-row">
              <span class="pws-dot" :style="{ backgroundColor: item.dotColor }" aria-hidden="true" />
              <span class="pws-mono-code">{{ item.code }}</span>
              <div class="min-w-0 flex-1">
                <div class="truncate text-[13px] font-medium text-[var(--p-text)]">{{ item.title }}</div>
                <div class="mt-0.5 flex items-center gap-2 text-[11px] text-[var(--p-faint)]">
                  <span>{{ item.source }}</span>
                  <span>·</span>
                  <span>{{ item.time }}</span>
                </div>
              </div>
              <button
                type="button"
                class="pws-triage-btn"
                @click="triageInboxItem(item)"
              >
                归入：{{ item.targetNode }} ↵
              </button>
            </li>
          </ul>

          <div v-else class="pws-inbox-zero">
            <Sparkles class="size-5 text-[var(--p-status-ok)]" />
            <h3>Inbox Zero · 收件箱已清零</h3>
            <p>所有捕获灵感均已安全归入长期知识树，你可以继续在上方输入新条目，或重置演示队列。</p>
            <button type="button" class="portal-pill" @click="resetInboxDemo">
              <RotateCcw class="size-3.5" /> 重置演示条目
            </button>
          </div>
        </section>

        <!-- STAGE 02: KNOWLEDGE TREE & INTERACTIVE SVG DOT-MATRIX GRAPH -->
        <section v-else-if="activeStageId === 'tree'" class="pws-stage-body pws-graph-split" aria-label="知识树与工程点阵图谱演示">
          <div class="pws-graph-canvas-wrap">
            <div class="pws-canvas-toolbar">
              <span class="portal-micro">GRAPH VIEW · CLICK ANY NODE</span>
              <span class="pws-canvas-legend">
                <span><i style="background: var(--p-status-ok)" />完成</span>
                <span><i style="background: var(--p-status-info)" />进行</span>
                <span><i style="background: var(--p-status-warn)" />复核</span>
                <span><i style="background: var(--p-status-purple)" />待办</span>
              </span>
            </div>

            <svg
              class="pws-graph-svg"
              viewBox="0 0 460 286"
              role="img"
              aria-label="交互式知识图谱画布，点击节点查看右侧详情"
            >
              <!-- Edges -->
              <g v-for="edge in demoGraphEdges" :key="`${edge.from}-${edge.to}`">
                <line
                  v-if="nodeById.get(edge.from) && nodeById.get(edge.to)"
                  :x1="nodeById.get(edge.from)!.x"
                  :y1="nodeById.get(edge.from)!.y"
                  :x2="nodeById.get(edge.to)!.x"
                  :y2="nodeById.get(edge.to)!.y"
                  :class="edge.kind === 'link' ? 'pws-edge-link' : 'pws-edge-tree'"
                />
              </g>

              <!-- Nodes -->
              <g
                v-for="node in demoGraphNodes"
                :key="node.id"
                class="pws-graph-node"
                :class="{ 'is-selected': node.id === selectedGraphNodeId }"
                :transform="`translate(${node.x}, ${node.y})`"
                tabindex="0"
                role="button"
                :aria-label="`选中图谱节点 ${node.name}`"
                @click="selectedGraphNodeId = node.id"
                @keydown.enter.prevent="selectedGraphNodeId = node.id"
                @keydown.space.prevent="selectedGraphNodeId = node.id"
              >
                <circle
                  v-if="node.id === selectedGraphNodeId"
                  r="27"
                  class="pws-node-halo"
                  :style="{ stroke: node.ringColor }"
                />
                <circle r="21" class="pws-node-core" />
                <circle r="19" class="pws-node-track" />
                <circle
                  r="19"
                  class="pws-node-arc"
                  :style="{ stroke: node.ringColor, strokeDasharray: nodeCompletionArc(node) }"
                  transform="rotate(-90)"
                />
                <circle r="4.5" :style="{ fill: node.ringColor }" />
                <text y="35" text-anchor="middle" class="pws-node-label">{{ node.short }}</text>
              </g>
            </svg>
          </div>

          <!-- Right Node Inspector -->
          <aside class="pws-inspector" aria-label="图谱节点检查器">
            <div class="portal-micro">NODE INSPECTOR</div>
            <div class="pws-insp-title-row">
              <h3>{{ selectedGraphNode.name }}</h3>
              <span class="pws-status-pill" :style="{ color: selectedGraphNode.ringColor }">
                {{ selectedGraphNode.statusLabel }}
              </span>
            </div>

            <!-- 5-color NodeProgressBar -->
            <div class="pws-progress-block">
              <div class="pws-seg-bar" aria-label="五色分段进度条">
                <span
                  v-if="selectedGraphNode.done"
                  :style="{ flex: selectedGraphNode.done, background: 'var(--p-status-ok)' }"
                />
                <span
                  v-if="selectedGraphNode.inProgress"
                  :style="{ flex: selectedGraphNode.inProgress, background: 'var(--p-status-info)' }"
                />
                <span
                  v-if="selectedGraphNode.review"
                  :style="{ flex: selectedGraphNode.review, background: 'var(--p-status-warn)' }"
                />
                <span
                  v-if="selectedGraphNode.todo"
                  :style="{ flex: selectedGraphNode.todo, background: 'var(--p-status-purple)' }"
                />
                <span
                  v-if="selectedGraphNode.backlog"
                  :style="{ flex: selectedGraphNode.backlog, background: 'var(--p-faint)' }"
                />
              </div>
              <div class="pws-progress-stats">
                <span>已完成 {{ selectedGraphNode.done }}</span>
                <span>·</span>
                <span>进行中 {{ selectedGraphNode.inProgress }}</span>
                <span>·</span>
                <span>待复核 {{ selectedGraphNode.review }}</span>
              </div>
            </div>

            <div class="pws-insp-section">
              <div class="portal-micro">双向关联节点</div>
              <div class="pws-link-chips">
                <button
                  v-for="linkId in selectedGraphNode.linkedIds"
                  :key="linkId"
                  type="button"
                  class="pws-link-chip"
                  @click="selectedGraphNodeId = linkId"
                >
                  <FolderTree class="size-3" />
                  {{ nodeById.get(linkId)?.short }}
                </button>
              </div>
            </div>

            <div class="pws-insp-section">
              <div class="portal-micro">直属任务清单</div>
              <ul class="pws-insp-tasks">
                <li v-for="t in selectedGraphNode.tasks" :key="t.code">
                  <span class="pws-dot" :style="{ backgroundColor: t.color }" />
                  <span class="pws-mono-code">{{ t.code }}</span>
                  <span class="min-w-0 flex-1 truncate">{{ t.title }}</span>
                </li>
              </ul>
            </div>
          </aside>
        </section>

        <!-- STAGE 03: CYCLES & MILESTONES -->
        <section v-else-if="activeStageId === 'cycles'" class="pws-stage-body pws-cycles-view" aria-label="周期规划与里程碑推进演示">
          <div class="pws-cycle-hero">
            <div class="pws-cycle-hero-top">
              <div>
                <div class="flex items-center gap-2">
                  <span class="pws-status-pill" style="color: var(--p-status-info)">活跃周期</span>
                  <span class="pws-mono-code">12.14 – 12.20 · 剩余 3 天</span>
                </div>
                <h2 class="mt-1.5 text-[15px] font-semibold">W48 · 数据库内核与共识攻坚</h2>
              </div>
              <div class="flex items-center gap-2.5">
                <div class="text-right">
                  <div class="font-mono text-lg font-bold leading-none">{{ cyclePercent }}%</div>
                  <div class="mt-0.5 font-mono text-[10px] text-[var(--p-faint)]">
                    {{ cycleDoneCount }} / {{ cycleTotalCount }} 完成
                  </div>
                </div>
                <button
                  type="button"
                  class="pws-rollover-btn"
                  :class="{ 'is-done': rolloverScheduled }"
                  @click="rolloverScheduled = !rolloverScheduled"
                >
                  {{ rolloverScheduled ? `已排期顺延 ${cycleRemainingCount} 项 → W49` : '未完成顺延 → W49' }}
                </button>
              </div>
            </div>

            <div class="pws-seg-bar mt-3">
              <span :style="{ flex: cycleDoneCount, background: 'var(--p-status-ok)' }" />
              <span
                v-if="cycleRemainingCount > 0"
                :style="{ flex: cycleRemainingCount, background: 'var(--p-status-info)' }"
              />
            </div>
          </div>

          <div class="pws-cycles-grid">
            <div class="pws-milestone-card">
              <div class="portal-micro">MILESTONE TARGET</div>
              <h3 class="mt-1.5 text-[13.5px] font-semibold">
                MLS-04 · 独立通过 MIT 6.824 Lab 2B 全部测试
              </h3>
              <p class="mt-1.5 text-[12px] leading-relaxed text-[var(--p-muted)]">
                横跨「共识协议」与「WAL 预写日志」两个知识板块推进，任务主归属始终保持稳定。
              </p>
              <div class="pws-milestone-meta">
                <span>目标日期：12月20日</span>
                <span>剩余待办：{{ cycleRemainingCount }} 项</span>
              </div>
            </div>

            <div class="pws-cycle-tasks-card">
              <div class="mb-2 flex items-center justify-between">
                <span class="portal-micro">点击任务圆圈实时推进进度</span>
                <span class="font-mono text-[10px] text-[var(--p-faint)]">LIVE PROGRESS</span>
              </div>
              <ul class="pws-cycle-list">
                <li v-for="task in cycleTasks.slice(4)" :key="task.id" class="pws-cycle-row">
                  <button
                    type="button"
                    class="pws-check-circle"
                    :class="{ 'is-checked': task.done }"
                    :aria-label="`切换任务 ${task.code} 完成状态`"
                    :aria-pressed="task.done"
                    @click="toggleCycleTask(task.id)"
                  >
                    <Check v-if="task.done" class="size-3" />
                  </button>
                  <span class="pws-mono-code">{{ task.code }}</span>
                  <span class="min-w-0 flex-1 truncate" :class="{ 'line-through opacity-55': task.done }">
                    {{ task.title }}
                  </span>
                  <span class="pws-node-tag">{{ task.nodeName }}</span>
                </li>
              </ul>
            </div>
          </div>
        </section>

        <!-- STAGE 04: TASK DETAIL DRAWER & FEYNMAN REVIEW -->
        <section v-else-if="activeStageId === 'feynman'" class="pws-stage-body pws-feynman-split" aria-label="任务详情与费曼复述卡演示">
          <div class="pws-task-context">
            <div class="flex items-center justify-between gap-2">
              <span class="pws-mono-code">SYS-14</span>
              <span class="pws-status-pill" style="color: var(--p-status-info)">进行中</span>
            </div>
            <h2 class="mt-1.5 text-[14.5px] font-semibold leading-snug">
              Raft Leader Election 与 Figure 8 提交安全性
            </h2>

            <div class="pws-dep-chip">
              <Check class="size-3 text-[var(--p-status-ok)]" />
              <span>先修依赖：SYS-11 心跳机制已满足</span>
            </div>

            <div class="pws-notion-chip">
              <Lock class="size-3 text-[var(--p-status-ok)]" />
              <span>Notion 已加密归档 · AES-256-GCM</span>
            </div>

            <div class="mt-3 border-t border-[var(--p-line)] pt-3">
              <div class="portal-micro mb-2">复述历史时间轴</div>
              <ul class="pws-timeline">
                <li v-for="(item, idx) in feynmanHistory" :key="idx">
                  <span class="pws-dot" :style="{ backgroundColor: item.color }" />
                  <div class="min-w-0 flex-1">
                    <div class="flex items-center gap-1.5 text-[11px]">
                      <strong :style="{ color: item.color }">{{ item.outcome }}</strong>
                      <span class="text-[var(--p-faint)]">{{ item.date }}</span>
                    </div>
                    <p class="mt-0.5 text-[11px] leading-snug text-[var(--p-muted)]">{{ item.note }}</p>
                  </div>
                </li>
              </ul>
            </div>
          </div>

          <div class="pws-feynman-card">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex items-center gap-1.5">
                <BookOpenCheck class="size-4 text-[var(--p-status-ok)]" />
                <span class="text-[12.5px] font-semibold">费曼独立复述笔记 (Markdown)</span>
              </div>
              <span class="pws-status-pill" :style="{ color: activeMasteryConfig.color }">
                {{ activeMasteryConfig.label }}
              </span>
            </div>

            <div class="pws-md-preview">
              <blockquote>为什么 Raft Leader 不能直接提交前任任期（prevTerm）的日志条目？</blockquote>
              <p>
                即使前任任期日志已复制到多数派，仍可能被拥有更高 Term 的新 Leader 覆盖；只有当<strong>当前任期的新日志</strong>达成多数派提交时，之前的日志才由 Log Matching 性质被间接永久提交。
              </p>
              <pre><code>if log[N].term == currentTerm &amp;&amp; replicatedCount(N) &gt; peers/2 {
    commitIndex = N // 安全推进状态机
}</code></pre>
            </div>

            <div class="pws-mastery-switch" role="group" aria-label="切换费曼掌握度自评">
              <button
                v-for="level in (['solid', 'fuzzy', 'revisit'] as const)"
                :key="level"
                type="button"
                class="pws-mastery-btn"
                :class="{ 'is-active': activeMastery === level }"
                :aria-pressed="activeMastery === level"
                @click="activeMastery = level"
              >
                <span class="pws-dot" :style="{ backgroundColor: masteryConfigs[level].color }" />
                <span>{{ masteryConfigs[level].short }}</span>
                <span class="pws-mono-code">{{ masteryConfigs[level].interval }}</span>
              </button>
            </div>

            <div class="pws-mastery-foot">
              <span>下次排期：<strong class="font-mono text-[var(--p-text)]">{{ activeMasteryConfig.nextDate }}</strong></span>
              <span class="truncate">{{ activeMasteryConfig.summary }}</span>
            </div>
          </div>
        </section>

        <!-- STAGE 05: AI AGENT MCP REALTIME DUAL-PANE -->
        <section v-else class="pws-stage-body pws-mcp-split" aria-label="AI Agent MCP 实时双向同步演示">
          <div class="pws-terminal">
            <div class="pws-terminal-bar">
              <div class="flex items-center gap-1.5">
                <Terminal class="size-3.5 text-[var(--p-status-info)]" />
                <span class="font-mono text-[11px]">claude-code — /mcp</span>
              </div>
              <button type="button" class="pws-sim-btn" @click="simulateMcpWrite">
                <Play class="size-3" /> 模拟 AI 写入
              </button>
            </div>
            <div class="pws-terminal-body">
              <div
                v-for="(line, idx) in mcpTerminalLogs"
                :key="idx"
                class="pws-term-line"
                :class="`is-${line.kind}`"
              >
                {{ line.text }}
              </div>
            </div>
          </div>

          <div class="pws-live-wb">
            <div class="pws-live-wb-head">
              <div>
                <div class="portal-micro">LEARNING OS · LIVE STREAM</div>
                <h3 class="mt-0.5 text-[13.5px] font-semibold">AI Agent 原生协作，工作台毫秒级同步</h3>
              </div>
              <span class="pws-sse-toast" :class="{ 'is-pulsing': mcpJustSynced }">
                <Zap class="size-3" />
                {{ mcpJustSynced ? '⚡ AI 已同步更新 · SSE' : 'SSE 监听中' }}
              </span>
            </div>

            <ul class="pws-mcp-entries">
              <li
                v-for="entry in mcpWorkbenchEntries"
                :key="entry.id"
                class="pws-mcp-entry"
                :class="{ 'is-fresh': entry.isFresh }"
              >
                <span class="pws-mcp-tag">MCP</span>
                <span class="pws-mono-code">{{ entry.code }}</span>
                <div class="min-w-0 flex-1">
                  <div class="truncate text-[12.5px] font-medium">{{ entry.title }}</div>
                  <div class="text-[10.5px] text-[var(--p-faint)]">{{ entry.source }} · {{ entry.time }}</div>
                </div>
                <ArrowRight class="size-3.5 shrink-0 opacity-40" />
              </li>
            </ul>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.pws-root {
  margin-top: 34px;
}

.pws-stage-bar {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-bottom: 16px;
}

.pws-stage-step {
  font-family: var(--p-mono);
  font-size: 10px;
  opacity: 0.65;
}

.pws-dot {
  width: 7px;
  height: 7px;
  border-radius: 999px;
  flex-shrink: 0;
}

.pws-mono-code {
  font-family: var(--p-mono);
  font-size: 10.5px;
  color: var(--p-faint);
  flex-shrink: 0;
}

/* WINDOW CHROME */
.pws-window-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 16px;
  border-bottom: 1px solid var(--p-line);
  background: var(--p-glass);
}

.pws-chrome-left,
.pws-chrome-right {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.pws-traffic-lights {
  display: inline-flex;
  gap: 6px;
  flex-shrink: 0;
}

.pws-traffic-lights span {
  width: 9px;
  height: 9px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-glass-hover);
}

.pws-chrome-btn {
  display: inline-grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  color: var(--p-muted);
  cursor: pointer;
  flex-shrink: 0;
}

.pws-chrome-btn:hover {
  color: var(--p-text);
  border-color: var(--p-line-strong);
}

.pws-breadcrumb {
  display: flex;
  align-items: center;
  gap: 5px;
  font-family: var(--p-mono);
  font-size: 11px;
  color: var(--p-muted);
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
}

.pws-breadcrumb .is-current {
  color: var(--p-text);
  font-weight: 600;
}

.pws-sse-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-muted);
  white-space: nowrap;
}

.pws-sse-pill i {
  width: 6px;
  height: 6px;
  border-radius: 999px;
  background: var(--p-status-ok);
  box-shadow: 0 0 8px var(--p-status-ok);
}

.pws-kbd-chip {
  padding: 2px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-faint);
}

/* WORKBENCH LAYOUT */
.pws-shell {
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  min-height: 396px;
  background: var(--p-surface);
}

.pws-shell.is-sidebar-collapsed {
  grid-template-columns: minmax(0, 1fr);
}

/* LEFT SIDEBAR */
.pws-sidebar {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px 10px;
  border-right: 1px solid var(--p-line);
  background: var(--p-bg);
  min-width: 0;
}

.pws-ws-head {
  display: flex;
  align-items: center;
  gap: 5px;
}

.pws-ws-pill {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  flex: 1;
  padding: 4px 6px;
  border-radius: 7px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
}

.pws-ws-mark {
  display: grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border-radius: 5px;
  background: var(--p-button);
  color: var(--p-button-text);
  font-family: var(--p-mono);
  font-size: 9.5px;
  font-weight: 700;
  flex-shrink: 0;
}

.pws-mini-icon-btn {
  display: inline-grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  color: var(--p-muted);
  cursor: pointer;
  flex-shrink: 0;
}

.pws-mini-icon-btn:hover {
  color: var(--p-text);
  border-color: var(--p-line-strong);
}

.pws-side-section {
  display: grid;
  gap: 2px;
}

.pws-nav-row,
.pws-tree-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 6px 8px;
  border-radius: 7px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--p-muted);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
  transition: background 0.14s, color 0.14s, border-color 0.14s;
}

.pws-nav-row:hover,
.pws-tree-row:hover {
  background: var(--p-glass-hover);
  color: var(--p-text);
}

.pws-nav-row.is-active,
.pws-tree-row.is-active {
  background: var(--p-surface-elevated);
  border-color: var(--p-line-strong);
  color: var(--p-text);
  font-weight: 560;
  box-shadow: var(--p-inset);
}

.pws-nav-badge {
  margin-left: auto;
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-faint);
}

.pws-badge-ok {
  color: var(--p-status-ok);
}

.pws-tree-section {
  padding-top: 8px;
  border-top: 1px solid var(--p-line);
  display: grid;
  gap: 6px;
}

.pws-tree-title {
  display: flex;
  align-items: center;
  gap: 5px;
  padding-inline: 6px;
}

.pws-tree-group {
  display: grid;
  gap: 2px;
}

.pws-tree-children {
  padding-left: 14px;
  display: grid;
  gap: 2px;
}

.pws-mini-bar {
  margin-left: auto;
  width: 24px;
  height: 3px;
  border-radius: 999px;
  background: var(--p-line);
  overflow: hidden;
  flex-shrink: 0;
}

.pws-mini-bar i {
  display: block;
  height: 100%;
  border-radius: 999px;
}

.pws-account-footer {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 8px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
}

.pws-avatar {
  display: grid;
  place-items: center;
  width: 24px;
  height: 24px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  box-shadow: var(--p-inset);
  font-family: var(--p-mono);
  font-size: 11px;
  font-weight: 700;
  flex-shrink: 0;
}

.pws-online-dot {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: var(--p-status-ok);
}

.pws-stage-body {
  min-width: 0;
  padding: 18px 20px;
}

/* STAGE 01: INBOX */
.pws-inbox-view {
  display: grid;
  align-content: start;
  gap: 14px;
}

.pws-capture-modal {
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  box-shadow: var(--p-inset), 0 12px 26px var(--p-shadow);
  display: grid;
  gap: 9px;
}

.pws-capture-modal-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.pws-capture-input-row {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 6px 8px 6px 11px;
  border-radius: 9px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
}

.pws-capture-input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--p-text);
  font-size: 13px;
}

.pws-capture-input::placeholder {
  color: var(--p-faint);
}

.pws-capture-submit {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 11px;
  border-radius: 7px;
  border: 0;
  background: var(--p-button);
  color: var(--p-button-text);
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
}

.pws-inbox-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.pws-inbox-header h2 {
  font-size: 13.5px;
  font-weight: 600;
}

.pws-count-chip,
.pws-feedback-pill {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 10.5px;
  color: var(--p-muted);
}

.pws-feedback-pill {
  color: var(--p-status-ok);
  border-color: color-mix(in srgb, var(--p-status-ok) 40%, var(--p-line));
}

.pws-inbox-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.pws-inbox-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--p-line);
  background: var(--p-glass);
}

.pws-triage-btn {
  padding: 5px 10px;
  border-radius: 7px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  color: var(--p-text);
  font-size: 11px;
  font-weight: 550;
  cursor: pointer;
  white-space: nowrap;
  flex-shrink: 0;
}

.pws-triage-btn:hover {
  background: var(--p-button);
  color: var(--p-button-text);
}

.pws-inbox-zero {
  padding: 28px 16px;
  border-radius: 12px;
  border: 1px dashed var(--p-line-strong);
  background: var(--p-glass);
  display: grid;
  justify-items: center;
  text-align: center;
  gap: 8px;
}

.pws-inbox-zero h3 {
  font-size: 14.5px;
  font-weight: 600;
}

.pws-inbox-zero p {
  max-width: 42ch;
  font-size: 12px;
  color: var(--p-muted);
}

/* STAGE 02: GRAPH VIEW */
.pws-graph-split {
  padding: 0;
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(240px, 0.9fr);
}

.pws-graph-canvas-wrap {
  padding: 14px 16px;
  border-right: 1px solid var(--p-line);
  background-color: var(--p-bg);
  background-image: radial-gradient(circle, var(--p-line-strong) 1px, transparent 1px);
  background-size: 18px 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.pws-canvas-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.pws-canvas-legend {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-size: 10.5px;
  color: var(--p-muted);
}

.pws-canvas-legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.pws-canvas-legend i {
  width: 6px;
  height: 6px;
  border-radius: 999px;
}

.pws-graph-svg {
  width: 100%;
  height: 292px;
  display: block;
}

.pws-edge-tree {
  stroke: var(--p-line-strong);
  stroke-width: 1.5;
}

.pws-edge-link {
  stroke: var(--p-muted);
  stroke-width: 1.2;
  stroke-dasharray: 4 4;
  opacity: 0.7;
}

.pws-graph-node {
  cursor: pointer;
  outline: none;
}

.pws-node-core {
  fill: var(--p-surface-elevated);
  stroke: var(--p-line-strong);
  stroke-width: 1;
}

.pws-node-track {
  fill: none;
  stroke: var(--p-line);
  stroke-width: 2.4;
}

.pws-node-arc {
  fill: none;
  stroke-width: 2.6;
  stroke-linecap: round;
}

.pws-node-halo {
  fill: none;
  stroke-width: 1.4;
  opacity: 0.5;
}

.pws-node-label {
  fill: var(--p-text);
  font-size: 11px;
  font-weight: 560;
}

.pws-inspector {
  padding: 16px 18px;
  background: var(--p-surface-elevated);
  display: grid;
  align-content: start;
  gap: 12px;
}

.pws-insp-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.pws-insp-title-row h3 {
  font-size: 14.5px;
  font-weight: 620;
}

.pws-status-pill {
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 10px;
  font-weight: 600;
}

.pws-progress-block {
  display: grid;
  gap: 6px;
}

.pws-seg-bar {
  display: flex;
  height: 7px;
  gap: 2px;
  border-radius: 999px;
  overflow: hidden;
  background: var(--p-bg);
}

.pws-seg-bar span {
  height: 100%;
  border-radius: 999px;
  transition: flex 0.25s ease;
}

.pws-progress-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 11px;
  color: var(--p-muted);
}

.pws-insp-section {
  padding-top: 10px;
  border-top: 1px solid var(--p-line);
  display: grid;
  gap: 7px;
}

.pws-link-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.pws-link-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-bg);
  color: var(--p-text);
  font-size: 11px;
  cursor: pointer;
}

.pws-link-chip:hover {
  border-color: var(--p-text);
}

.pws-insp-tasks {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 6px;
}

.pws-insp-tasks li {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 11.5px;
  color: var(--p-text);
}

/* STAGE 03: CYCLES */
.pws-cycles-view {
  display: grid;
  align-content: start;
  gap: 14px;
}

.pws-cycle-hero {
  padding: 15px 16px;
  border-radius: 12px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  box-shadow: var(--p-inset);
}

.pws-cycle-hero-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.pws-rollover-btn {
  padding: 6px 11px;
  border-radius: 8px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-bg);
  color: var(--p-text);
  font-size: 11.5px;
  font-weight: 560;
  cursor: pointer;
}

.pws-rollover-btn.is-done {
  border-color: color-mix(in srgb, var(--p-status-ok) 50%, var(--p-line));
  color: var(--p-status-ok);
}

.pws-cycles-grid {
  display: grid;
  grid-template-columns: minmax(0, 0.85fr) minmax(0, 1.3fr);
  gap: 12px;
}

.pws-milestone-card,
.pws-cycle-tasks-card {
  padding: 14px;
  border-radius: 11px;
  border: 1px solid var(--p-line);
  background: var(--p-glass);
}

.pws-milestone-meta {
  margin-top: 14px;
  padding-top: 10px;
  border-top: 1px solid var(--p-line);
  display: flex;
  justify-content: space-between;
  font-family: var(--p-mono);
  font-size: 10.5px;
  color: var(--p-faint);
}

.pws-cycle-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 7px;
}

.pws-cycle-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-size: 12px;
}

.pws-check-circle {
  display: inline-grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 999px;
  border: 1.5px solid var(--p-line-strong);
  background: var(--p-bg);
  color: transparent;
  cursor: pointer;
  flex-shrink: 0;
}

.pws-check-circle.is-checked {
  border-color: var(--p-status-ok);
  background: var(--p-status-ok);
  color: #0b0c0e;
}

.pws-node-tag {
  padding: 2px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-size: 10px;
  color: var(--p-muted);
  flex-shrink: 0;
}

/* STAGE 04: FEYNMAN */
.pws-feynman-split {
  display: grid;
  grid-template-columns: minmax(0, 0.85fr) minmax(0, 1.3fr);
  gap: 14px;
}

.pws-task-context,
.pws-feynman-card {
  padding: 15px;
  border-radius: 11px;
  border: 1px solid var(--p-line);
  background: var(--p-glass);
  display: grid;
  align-content: start;
  gap: 10px;
}

.pws-feynman-card {
  background: var(--p-surface-elevated);
  border-color: var(--p-line-strong);
  box-shadow: var(--p-inset);
}

.pws-dep-chip,
.pws-notion-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 9px;
  border-radius: 7px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-size: 11px;
  color: var(--p-muted);
}

.pws-timeline {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 9px;
}

.pws-timeline li {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.pws-timeline .pws-dot {
  margin-top: 4px;
}

.pws-md-preview {
  display: grid;
  gap: 9px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--p-muted);
}

.pws-md-preview blockquote {
  margin: 0;
  padding: 6px 10px;
  border-left: 2px solid var(--p-status-info);
  background: var(--p-bg);
  color: var(--p-text);
  font-weight: 550;
  border-radius: 0 6px 6px 0;
}

.pws-md-preview pre {
  margin: 0;
  padding: 9px 11px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 11px;
  color: var(--p-text);
  overflow-x: auto;
}

.pws-mastery-switch {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 7px;
}

.pws-mastery-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 7px 8px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  color: var(--p-muted);
  font-size: 11.5px;
  font-weight: 560;
  cursor: pointer;
}

.pws-mastery-btn.is-active {
  border-color: var(--p-line-strong);
  background: var(--p-surface);
  color: var(--p-text);
  box-shadow: var(--p-inset);
}

.pws-mastery-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--p-line);
  font-size: 11px;
  color: var(--p-muted);
}

/* STAGE 05: MCP DUAL-PANE */
.pws-mcp-split {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 1.05fr);
  gap: 14px;
}

.pws-terminal {
  border-radius: 11px;
  border: 1px solid var(--p-line-strong);
  background: #0d0f13;
  color: #e6e7ec;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.pws-terminal-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 9px 12px;
  border-bottom: 1px solid #ffffff16;
  background: #14171e;
}

.pws-sim-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border-radius: 6px;
  border: 1px solid #ffffff28;
  background: #e8e8eb;
  color: #16181d;
  font-size: 11px;
  font-weight: 650;
  cursor: pointer;
}

.pws-sim-btn:hover {
  background: #ffffff;
}

.pws-terminal-body {
  padding: 12px 13px;
  display: grid;
  gap: 8px;
  font-family: var(--p-mono);
  font-size: 11px;
  line-height: 1.55;
  overflow-x: auto;
}

.pws-term-line.is-cmd {
  color: #f3f4f6;
}

.pws-term-line.is-req {
  color: #93c5fd;
}

.pws-term-line.is-res {
  color: #34d399;
}

.pws-live-wb {
  padding: 14px;
  border-radius: 11px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  display: grid;
  align-content: start;
  gap: 12px;
}

.pws-live-wb-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.pws-sse-toast {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border-radius: 999px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-muted);
}

.pws-sse-toast.is-pulsing {
  border-color: color-mix(in srgb, var(--p-status-ok) 55%, var(--p-line));
  color: var(--p-status-ok);
  box-shadow: 0 0 12px color-mix(in srgb, var(--p-status-ok) 25%, transparent);
}

.pws-mcp-entries {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.pws-mcp-entry {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 11px;
  border-radius: 9px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
}

.pws-mcp-entry.is-fresh {
  border-color: color-mix(in srgb, var(--p-status-ok) 50%, var(--p-line-strong));
  background: var(--p-surface);
  box-shadow: var(--p-inset);
}

.pws-mcp-tag {
  padding: 2px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  font-family: var(--p-mono);
  font-size: 9.5px;
  font-weight: 700;
  color: var(--p-status-info);
  flex-shrink: 0;
}

@media (max-width: 1024px) {
  .pws-shell {
    grid-template-columns: minmax(0, 1fr);
  }
  .pws-sidebar {
    display: none;
  }
}

@media (max-width: 820px) {
  .pws-graph-split,
  .pws-cycles-grid,
  .pws-feynman-split,
  .pws-mcp-split {
    grid-template-columns: minmax(0, 1fr);
  }
  .pws-graph-canvas-wrap {
    border-right: 0;
    border-bottom: 1px solid var(--p-line);
  }
  .pws-mastery-switch {
    grid-template-columns: minmax(0, 1fr);
  }
  .pws-inbox-row {
    flex-wrap: wrap;
  }
  .pws-chrome-right .pws-kbd-chip {
    display: none;
  }
}
</style>
