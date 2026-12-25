<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, useTemplateRef } from 'vue'
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  Check,
  Copy,
  Cpu,
  Download,
  FileCode2,
  Info,
  KeyRound,
  Monitor,
  Search,
  Server,
  ShieldCheck,
} from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { fetchPublicOpenApi, getCachedPublicOpenApi, type OpenApiDocument } from '@/api/openapi'
import { fetchLearningOsSkill, MCP_SKILL_CLIENTS, skillInstallCommand } from '@/api/mcpSkill'
import '@/modules/portal/portal.css'
import PortalFooter from '@/modules/portal/components/PortalFooter.vue'
import PortalTopBar from '@/modules/portal/components/PortalTopBar.vue'
import { useMotionBudget } from '@/modules/portal/composables/useMotionBudget'
import { usePortalTheme } from '@/modules/portal/composables/usePortalTheme'
import { moveSpotlight } from '@/modules/portal/composables/useSpotlight'
import CodeBlock from '@/modules/docs/CodeBlock.vue'
import OpenApiExplorer from '@/modules/docs/OpenApiExplorer.vue'
import {
  AUTH_ENDPOINT_DOCS,
  DOCS_NAV_ITEMS,
  DOCS_SECTION_TOC,
  MCP_TOOL_DOCS,
  SELF_HOSTING_ENV_VARS,
  type DocsSectionId,
} from '@/modules/docs/docsData'

const root = ref<HTMLElement>()
const route = useRoute()
const router = useRouter()
const { portalTheme } = usePortalTheme()
const motionIdle = useMotionBudget(root)

const currentOrigin = computed(() =>
  typeof window !== 'undefined' && window.location?.origin
    ? window.location.origin
    : 'https://learning.example.com',
)

const DESKTOP_RELEASE_URL = 'https://github.com/Han-B1ng/learning-os/releases/latest'

const VALID_SECTIONS = new Set<DocsSectionId>(['overview', 'auth', 'mcp', 'api', 'self-hosting'])

const activeSection = computed<DocsSectionId>(() => {
  const raw = typeof route.params.section === 'string' ? route.params.section : ''
  return VALID_SECTIONS.has(raw as DocsSectionId) ? (raw as DocsSectionId) : 'overview'
})

const activeSectionIndex = computed(() =>
  Math.max(0, DOCS_NAV_ITEMS.findIndex((item) => item.id === activeSection.value)),
)
const prevSection = computed(() =>
  activeSectionIndex.value > 0 ? DOCS_NAV_ITEMS[activeSectionIndex.value - 1]! : null,
)
const nextSection = computed(() =>
  activeSectionIndex.value < DOCS_NAV_ITEMS.length - 1 ? DOCS_NAV_ITEMS[activeSectionIndex.value + 1]! : null,
)
const activeToc = computed(() => DOCS_SECTION_TOC[activeSection.value] ?? [])

const sectionSubtitle = computed(() => {
  switch (activeSection.value) {
    case 'auth':
      return 'DOCS · AUTH & SESSIONS'
    case 'mcp':
      return 'DOCS · MCP & AI AGENT'
    case 'api':
      return 'DOCS · OPENAPI REFERENCE'
    case 'self-hosting':
      return 'DOCS · SELF-HOSTING'
    default:
      return 'DOCS · ARCHITECTURE'
  }
})

const sectionIcons: Record<DocsSectionId, typeof BookOpen> = {
  overview: BookOpen,
  auth: KeyRound,
  mcp: Cpu,
  api: FileCode2,
  'self-hosting': Server,
}

function goSection(id: DocsSectionId, anchorId?: string) {
  const targetPath = id === 'overview' ? '/docs' : `/docs/${id}`
  void router.push(targetPath).then(() => {
    if (anchorId) {
      void nextTick(() => {
        const el = document.getElementById(anchorId)
        if (typeof el?.scrollIntoView === 'function') {
          el.scrollIntoView({ behavior: 'smooth', block: 'start' })
        }
      })
    }
  })
}

// Prefetch OpenAPI spec for 0ms /docs/api & global search
const openApiDoc = ref<OpenApiDocument | null>(getCachedPublicOpenApi())
const selectedOpenApiEndpointId = ref<string | null>(null)

onMounted(() => {
  if (!openApiDoc.value) {
    void fetchPublicOpenApi()
      .then((doc) => {
        openApiDoc.value = doc
      })
      .catch(() => {
        // OpenApiExplorer handles errors when user opens /docs/api.
      })
  }
})

// Auth endpoint dual-language tabs
const authCodeLang = ref<Record<string, 'curl' | 'fetch'>>({})
function getAuthLang(anchorId: string): 'curl' | 'fetch' {
  return authCodeLang.value[anchorId] ?? 'curl'
}
function setAuthLang(anchorId: string, lang: 'curl' | 'fetch') {
  authCodeLang.value = { ...authCodeLang.value, [anchorId]: lang }
}

// Global Instant Search (⌘K / /)
interface SearchResultItem {
  id: string
  group: string
  title: string
  subtitle: string
  badge?: string
  section: DocsSectionId
  anchorId?: string
  openApiEndpointId?: string
}

const searchInputRef = useTemplateRef<HTMLInputElement>('search-input')
const searchWrapRef = useTemplateRef<HTMLElement>('search-wrap')
const searchQuery = ref('')
const searchOpen = ref(false)
const activeResultIndex = ref(0)

const HTTP_METHODS = ['get', 'post', 'put', 'patch', 'delete'] as const

const openApiSearchItems = computed<SearchResultItem[]>(() => {
  const paths = openApiDoc.value?.paths
  if (!paths) return []
  const items: SearchResultItem[] = []
  for (const [pathKey, methods] of Object.entries(paths)) {
    for (const method of HTTP_METHODS) {
      const op = methods?.[method]
      if (!op) continue
      const upper = method.toUpperCase()
      const endpointId = `${upper} ${pathKey}`
      const tag = op.tags?.[0] ?? 'API'
      items.push({
        id: `oa:${endpointId}`,
        group: 'OpenAPI REST 接口',
        title: `${upper} ${pathKey}`,
        subtitle: op.summary ?? op.operationId ?? tag,
        badge: tag,
        section: 'api',
        openApiEndpointId: endpointId,
      })
    }
  }
  return items
})

const searchResultGroups = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return []

  const groups: Array<{ label: string; items: SearchResultItem[] }> = []

  const sectionHits: SearchResultItem[] = []
  for (const nav of DOCS_NAV_ITEMS) {
    const navMatch =
      nav.title.toLowerCase().includes(q) ||
      nav.description.toLowerCase().includes(q) ||
      nav.keywords.some((kw) => kw.toLowerCase().includes(q))
    if (navMatch) {
      sectionHits.push({
        id: `sec:${nav.id}`,
        group: '文档章节与小节',
        title: nav.title,
        subtitle: nav.description,
        badge: nav.group,
        section: nav.id,
      })
    }
    for (const toc of DOCS_SECTION_TOC[nav.id] ?? []) {
      if (toc.label.toLowerCase().includes(q)) {
        sectionHits.push({
          id: `toc:${nav.id}:${toc.id}`,
          group: '文档章节与小节',
          title: toc.label,
          subtitle: `${nav.shortLabel} · 页内锚点`,
          badge: '锚点',
          section: nav.id,
          anchorId: toc.id,
        })
      }
    }
  }
  if (sectionHits.length) groups.push({ label: '文档章节与小节', items: sectionHits.slice(0, 6) })

  const authHits: SearchResultItem[] = AUTH_ENDPOINT_DOCS.filter((ep) =>
    `${ep.method} ${ep.path} ${ep.summary} ${ep.notes}`.toLowerCase().includes(q),
  )
    .slice(0, 6)
    .map((ep) => ({
      id: `auth:${ep.anchorId}`,
      group: '认证与核心接口',
      title: `${ep.method} ${ep.path}`,
      subtitle: ep.summary,
      badge: ep.auth,
      section: 'auth',
      anchorId: ep.anchorId,
    }))
  if (authHits.length) groups.push({ label: '认证与核心接口', items: authHits })

  const oaHits = openApiSearchItems.value
    .filter((item) => `${item.title} ${item.subtitle} ${item.badge ?? ''}`.toLowerCase().includes(q))
    .slice(0, 8)
  if (oaHits.length) groups.push({ label: 'OpenAPI REST 接口', items: oaHits })

  const mcpHits: SearchResultItem[] = MCP_TOOL_DOCS.filter((tool) =>
    `${tool.name} ${tool.description} ${tool.permissions.join(' ')} ${tool.requiredParams}`.toLowerCase().includes(q),
  )
    .slice(0, 6)
    .map((tool) => ({
      id: `mcp:${tool.name}`,
      group: 'MCP 工具',
      title: tool.name,
      subtitle: tool.description,
      badge: tool.permissions.join('/'),
      section: 'mcp',
      anchorId: `mcp-tool-${tool.name}`,
    }))
  if (mcpHits.length) groups.push({ label: 'MCP 工具', items: mcpHits })

  const envHits: SearchResultItem[] = SELF_HOSTING_ENV_VARS.filter((env) =>
    `${env.name} ${env.description} ${env.example}`.toLowerCase().includes(q),
  )
    .slice(0, 5)
    .map((env) => ({
      id: `env:${env.name}`,
      group: '私有化部署环境变量',
      title: env.name,
      subtitle: env.description,
      badge: env.required,
      section: 'self-hosting',
      anchorId: 'deploy-env',
    }))
  if (envHits.length) groups.push({ label: '私有化部署环境变量', items: envHits })

  return groups
})

const flatSearchResults = computed(() => searchResultGroups.value.flatMap((g) => g.items))

function selectSearchResult(item: SearchResultItem) {
  searchOpen.value = false
  if (item.openApiEndpointId) {
    selectedOpenApiEndpointId.value = item.openApiEndpointId
    goSection('api')
    return
  }
  selectedOpenApiEndpointId.value = null
  goSection(item.section, item.anchorId)
}

function handleSearchInput() {
  searchOpen.value = Boolean(searchQuery.value.trim())
  activeResultIndex.value = 0
}

function handleSearchKeydown(event: KeyboardEvent) {
  if (!searchOpen.value || flatSearchResults.value.length === 0) {
    if (event.key === 'Escape') {
      searchOpen.value = false
      searchInputRef.value?.blur()
    }
    return
  }
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    activeResultIndex.value = (activeResultIndex.value + 1) % flatSearchResults.value.length
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    activeResultIndex.value =
      (activeResultIndex.value - 1 + flatSearchResults.value.length) % flatSearchResults.value.length
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const target = flatSearchResults.value[activeResultIndex.value]
    if (target) selectSearchResult(target)
  } else if (event.key === 'Escape') {
    event.preventDefault()
    searchOpen.value = false
  }
}

function handleGlobalKeydown(event: KeyboardEvent) {
  const target = event.target as HTMLElement | null
  const isTyping =
    target?.tagName === 'INPUT' || target?.tagName === 'TEXTAREA' || Boolean(target?.isContentEditable)

  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    searchInputRef.value?.focus()
    searchInputRef.value?.select()
    searchOpen.value = Boolean(searchQuery.value.trim())
    return
  }
  if (!isTyping && !event.metaKey && !event.ctrlKey && !event.altKey && event.key === '/') {
    event.preventDefault()
    searchInputRef.value?.focus()
    searchOpen.value = Boolean(searchQuery.value.trim())
  }
}

function handleDocumentPointerDown(event: PointerEvent) {
  if (!searchOpen.value) return
  if (searchWrapRef.value && !searchWrapRef.value.contains(event.target as Node)) {
    searchOpen.value = false
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown)
  window.addEventListener('pointerdown', handleDocumentPointerDown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleGlobalKeydown)
  window.removeEventListener('pointerdown', handleDocumentPointerDown)
})

const copiedToolboxKey = ref<'api' | 'mcp' | null>(null)
async function copyToolboxUrl(kind: 'api' | 'mcp') {
  const url = kind === 'api' ? `${currentOrigin.value}/api/v1` : `${currentOrigin.value}/mcp`
  try {
    await navigator.clipboard.writeText(url)
    copiedToolboxKey.value = kind
    window.setTimeout(() => {
      if (copiedToolboxKey.value === kind) copiedToolboxKey.value = null
    }, 1800)
  } catch {
    // Clipboard unavailable
  }
}

function scrollToAnchor(id: string) {
  const el = document.getElementById(id)
  if (typeof el?.scrollIntoView === 'function') {
    el.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
}

const skillMarkdown = ref('')
const skillPreview = ref(false)
const skillLoading = ref(false)
const skillCopied = ref(false)
const skillError = ref('')

async function showSkill(action: 'preview' | 'copy') {
  if (action === 'preview' && skillPreview.value) {
    skillPreview.value = false
    return
  }
  skillLoading.value = true
  skillError.value = ''
  skillCopied.value = false
  try {
    if (!skillMarkdown.value) skillMarkdown.value = await fetchLearningOsSkill()
    if (action === 'preview') {
      skillPreview.value = true
    } else {
      await navigator.clipboard.writeText(skillMarkdown.value)
      skillCopied.value = true
    }
  } catch {
    skillError.value = skillMarkdown.value ? '无法访问剪贴板' : '无法加载 SKILL.md，请重试'
  } finally {
    skillLoading.value = false
  }
}

const claudeCodeCmd = computed(
  () =>
    `claude mcp add --transport http learning-os "${currentOrigin.value}/mcp" \\\n  --header "Authorization: Bearer los_mcp_your_token_here"`,
)

const cursorMcpJson = computed(() =>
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

const mcpJsonRpcSample = computed(
  () => `curl -X POST "${currentOrigin.value}/mcp" \\
  -H "Content-Type: application/json" \\
  -H "Authorization: Bearer los_mcp_your_token_here" \\
  -d '{
    "jsonrpc": "2.0",
    "id": 1,
    "method": "tools/call",
    "params": {
      "name": "capture_inbox",
      "arguments": {
        "workspaceId": "<authorized-workspace-uuid>",
        "title": "梳理 Raft 日志压缩快照机制"
      }
    }
  }'`,
)

const sseSample = computed(
  () => `curl -N "${currentOrigin.value}/api/v1/workspaces/<workspaceId>/events" \\
  -H "Authorization: Bearer <accessToken>"

# 事件示例
event: connected
data: {"workspaceId":"<workspaceId>"}

event: workspace_changed
data: {"workspaceId":"<workspaceId>","entityType":"task","entityId":"<taskId>","action":"created","source":"mcp","occurredAt":"2026-12-15T02:30:00Z"}`,
)

const localDevCommands = `# 1. 启动本地 PostgreSQL（Docker Compose）
docker compose up -d postgres

# 2. 启动 Spring Boot 3.4 后端（自动执行 Flyway V001..V008）
mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=dev

# 3. 启动 Vue 3 前端开发服务器（代理 /api 与 /mcp 到 :8080）
npm --prefix frontend ci
npm --prefix frontend run dev

# 4. 可选：构建 Tauri v2 轻量桌面端
npm --prefix desktop ci
npm --prefix desktop run tauri build`
</script>

<template>
  <div
    ref="root"
    class="portal-shell docs-portal-shell"
    :data-portal-theme="portalTheme"
    :class="{ 'is-motion-idle': motionIdle }"
  >
    <div class="atmosphere" aria-hidden="true" />

    <PortalTopBar :subtitle="sectionSubtitle" scrolled-subtitle="DEVELOPER DOCUMENTATION">
      <template #center>
        <div ref="search-wrap" class="docs-search-wrap">
          <div class="docs-search">
            <Search class="size-3.5 shrink-0 text-[var(--p-muted)]" aria-hidden="true" />
            <input
              ref="search-input"
              v-model="searchQuery"
              type="search"
              class="docs-search-input"
              placeholder="搜索章节、OpenAPI 接口、MCP 工具或环境变量…"
              aria-label="搜索开发者文档"
              aria-autocomplete="list"
              :aria-expanded="searchOpen"
              @input="handleSearchInput"
              @focus="searchOpen = Boolean(searchQuery.trim())"
              @keydown="handleSearchKeydown"
            />
            <span class="docs-search-kbd" aria-hidden="true">
              <kbd>⌘K</kbd>
              <kbd>/</kbd>
            </span>
          </div>

          <div
            v-if="searchOpen"
            class="docs-search-dropdown"
            role="listbox"
            aria-label="全局文档搜索结果"
          >
            <p v-if="flatSearchResults.length === 0" class="docs-search-empty">
              未找到与「{{ searchQuery }}」匹配的章节、接口或工具。
            </p>
            <template v-else>
              <div v-for="group in searchResultGroups" :key="group.label" class="docs-search-group">
                <div class="docs-search-group-label">{{ group.label }}</div>
                <button
                  v-for="item in group.items"
                  :key="item.id"
                  type="button"
                  role="option"
                  class="docs-search-item"
                  :class="{ 'is-active': flatSearchResults[activeResultIndex]?.id === item.id }"
                  :aria-selected="flatSearchResults[activeResultIndex]?.id === item.id"
                  @click="selectSearchResult(item)"
                >
                  <div class="min-w-0 flex-1">
                    <div class="docs-search-item-title">{{ item.title }}</div>
                    <div class="docs-search-item-sub">{{ item.subtitle }}</div>
                  </div>
                  <span v-if="item.badge" class="docs-search-item-badge">{{ item.badge }}</span>
                </button>
              </div>
            </template>
          </div>
        </div>
      </template>
    </PortalTopBar>

    <div class="docs-layout">
      <!-- LEFT SIDEBAR -->
      <aside class="docs-sidebar" aria-label="文档目录">
        <div v-for="item in DOCS_NAV_ITEMS" :key="item.id" class="docs-nav-group">
          <p class="docs-nav-heading">{{ item.group }}</p>
          <button
            type="button"
            class="docs-nav-item"
            :class="{ 'is-active': activeSection === item.id }"
            :aria-current="activeSection === item.id ? 'page' : undefined"
            @click="goSection(item.id)"
          >
            <component :is="sectionIcons[item.id]" class="size-4 shrink-0" />
            <span class="truncate">{{ item.shortLabel }}</span>
          </button>
        </div>
      </aside>

      <!-- CENTER CONTENT -->
      <main class="docs-main">
        <!-- SECTION: OVERVIEW -->
        <article v-if="activeSection === 'overview'" class="docs-article">
          <header class="docs-header">
            <span class="portal-micro">01 / ARCHITECTURE &amp; QUICK START</span>
            <h1>Learning OS V3.7 架构总览</h1>
            <p>
              Learning OS 是面向个人与小团队长期学习及 AI Agent 协作的知识任务操作系统。系统采用
              <strong>Spring Boot 3.4 模块化单体</strong> + <strong>PostgreSQL 16 (Flyway V001..V009)</strong> +
              <strong>Vue 3 / TanStack Query / PWA</strong> + <strong>Tauri v2 双平台桌面端</strong>。
            </p>
          </header>

          <div class="portal-panel docs-callout">
            <Info class="size-4 shrink-0 text-[var(--p-status-info)]" aria-hidden="true" />
            <div>
              <strong>V3.7 智能间隔重复、协作与双平台桌面端升级</strong>
              <p>
                内置团队协作 RBAC、工作区 Markdown ZIP 导入导出、Web <code>⌘K</code> 全局全文检索、艾宾浩斯智能温习排期与学习复盘摘要、31 个 MCP 工具 + 官方 <code>SKILL.md</code>，以及 macOS / Windows 双平台 Tauri 桌面客户端。
              </p>
            </div>
          </div>

          <section id="overview-desktop" class="docs-section">
            <h2>桌面客户端下载（macOS / Windows）</h2>
            <div class="portal-panel docs-desktop-card">
              <div class="space-y-1.5">
                <span class="portal-micro">TAURI V2 · QUICK CAPTURE &amp; GLOBAL ⌘K</span>
                <p class="text-sm text-[var(--p-muted)]">
                  支持系统托盘常驻、任意界面 <code>⌘/Ctrl + Shift + Space</code> 悬浮快速入箱与工作台 <code>⌘K</code> 全局全文检索，零本地数据库依赖，通过 SSE 与主站实时同步。
                </p>
              </div>
              <div class="docs-desktop-btns">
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
            </div>
          </section>

          <section id="overview-architecture" class="docs-section">
            <h2>1. 系统架构全景</h2>
            <div class="docs-grid-2">
              <div class="portal-card docs-card" @pointermove="moveSpotlight">
                <h3>后端 10 大业务模块 + common</h3>
                <p>
                  <code>activity</code>、<code>graph</code>（严格只读）、<code>identity</code>、<code>integration</code>、
                  <code>knowledge</code>、<code>mcp</code>、<code>planning</code>、<code>task</code>、<code>workflow</code>、<code>workspace</code>
                  严格按包隔离，跨模块统一经 <code>.api.</code> 接口通信，由架构单测自动守护。
                </p>
              </div>
              <div class="portal-card docs-card" @pointermove="moveSpotlight">
                <h3>全链路低延迟架构</h3>
                <p>
                  <code>GET /api/v1/bootstrap</code> 并发 1-RTT 聚合返回会话、空间与工作台首屏数据；后端热缓存 + 0ms
                  事件驱动驱逐 + HikariCP 保活；前端 SWR 乐观水合 + SSE 实时失效 + 悬停预取。
                </p>
              </div>
            </div>
          </section>

          <section id="overview-domain" class="docs-section">
            <h2>2. 核心领域模型与多租户安全边界</h2>
            <div class="docs-flow">
              <span>User</span> → <span>Workspace</span> → <span>KnowledgeNode</span> → <span>Task / NodeWorkflow</span> →
              <span>Cycle &amp; Milestone / ReviewRecord</span>
            </div>
            <ul class="docs-ul">
              <li><strong>逻辑根与收件箱</strong>：<code>node_id IS NULL</code> 的任务即 Inbox，不计入知识节点五色统计。</li>
              <li><strong>五色子树聚合</strong>：蓝（进行中）&gt; 黄（待复核）&gt; 绿（全部完成且无待定）&gt; 紫（部分完成）&gt; 灰。</li>
              <li><strong>规划与复述独立</strong>：周期、里程碑与费曼复述绝不改变任务主归属，也不重置任务完成状态。</li>
              <li><strong>多租户所有权强校验</strong>：每个业务请求均校验 <code>owner_user_id == currentUser.id</code>，数据库同空间复合外键兜底隔离。</li>
            </ul>
          </section>

          <section id="overview-quickstart" class="docs-section">
            <h2>3. 快速跳转</h2>
            <div class="docs-quick-links">
              <button type="button" class="portal-card docs-quick-card" @pointermove="moveSpotlight" @click="goSection('auth')">
                <KeyRound class="size-4" />
                <div>
                  <strong>注册、登录与会话安全接口</strong>
                  <span>查看 /auth/register、/auth/login、/auth/refresh 的 cURL &amp; TypeScript 示例</span>
                </div>
              </button>
              <button type="button" class="portal-card docs-quick-card" @pointermove="moveSpotlight" @click="goSection('mcp')">
                <Cpu class="size-4" />
                <div>
                  <strong>MCP &amp; AI Agent 接入指南</strong>
                  <span>Claude Code / Cursor / Codex 配置、官方 Skill 与 MCP 工具清单</span>
                </div>
              </button>
              <button type="button" class="portal-card docs-quick-card" @pointermove="moveSpotlight" @click="goSection('api')">
                <FileCode2 class="size-4" />
                <div>
                  <strong>交互式 OpenAPI 接口字典</strong>
                  <span>0ms 浏览全部 REST 接口、JSON 负载结构并切换 cURL / fetch</span>
                </div>
              </button>
            </div>
          </section>
        </article>

        <!-- SECTION: AUTH -->
        <article v-else-if="activeSection === 'auth'" class="docs-article">
          <header class="docs-header">
            <span class="portal-micro">02 / AUTHENTICATION &amp; SESSION SECURITY</span>
            <h1>注册、登录与会话安全接口</h1>
            <p>
              Learning OS 采用标准 <code>HS256</code> Access JWT（默认 15 分钟）+ 数据库可吊销 Refresh Session（默认 30
              天）双令牌体系，支持浏览器 Cookie、原生 Bearer JWT 与 AI Agent 令牌三通道严格隔离。
            </p>
          </header>

          <div class="portal-panel docs-callout">
            <ShieldCheck class="size-4 shrink-0 text-[var(--p-status-ok)]" aria-hidden="true" />
            <div>
              <strong>安全提示 · Cookie 写请求 Origin 校验与 0ms 吊销</strong>
              <p>
                浏览器通过 Cookie 发起写请求时，服务端强制校验受信 <code>Origin / Referer</code>；任意登出、踢设备或改密事件都会 0ms 驱逐服务端热缓存并清空前端本地快照。
              </p>
            </div>
          </div>

          <section id="auth-channels" class="docs-section">
            <h2>三种鉴权方式对比</h2>
            <div class="docs-table-wrap">
              <table class="docs-table">
                <thead>
                  <tr>
                    <th>接入场景</th>
                    <th>凭据形态</th>
                    <th>适用端点</th>
                    <th>安全防护边界</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td><strong>浏览器 Web 端</strong></td>
                    <td><code>HttpOnly; SameSite=Lax</code> Cookie（Access + Refresh）</td>
                    <td><code>/api/v1/**</code></td>
                    <td>写请求强制校验可信 <code>Origin / Referer</code>；禁用 <code>/mcp</code></td>
                  </tr>
                  <tr>
                    <td><strong>原生桌面 / API 客户端</strong></td>
                    <td><code>Authorization: Bearer &lt;accessToken&gt;</code></td>
                    <td><code>/api/v1/**</code></td>
                    <td>通过 <code>/auth/login</code> 与 <code>/auth/refresh</code> 获取与轮换</td>
                  </tr>
                  <tr>
                    <td><strong>AI Agent（MCP）</strong></td>
                    <td><code>Authorization: Bearer los_mcp_*</code></td>
                    <td>仅 <code>/mcp</code></td>
                    <td>工作区白名单 + 最小权限；被 <code>AiTokenRestRejectionFilter</code> 拒绝访问普通 REST</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section id="auth-endpoints" class="docs-section">
            <h2>认证与会话生命周期接口清单</h2>
            <div class="docs-endpoint-stack">
              <div
                v-for="ep in AUTH_ENDPOINT_DOCS"
                :id="ep.anchorId"
                :key="`${ep.method}-${ep.path}`"
                class="portal-panel docs-endpoint-card"
              >
                <div class="docs-endpoint-head">
                  <span class="docs-method" :class="`docs-method--${ep.method.toLowerCase()}`">{{ ep.method }}</span>
                  <code class="docs-endpoint-path">{{ ep.path }}</code>
                  <span class="docs-auth-pill">{{ ep.auth }}</span>
                </div>
                <p class="mt-2 text-sm font-medium">{{ ep.summary }}</p>
                <p class="mt-1 text-xs leading-relaxed text-[var(--p-muted)]">{{ ep.notes }}</p>
                <p v-if="ep.rateLimit" class="mt-1.5 flex items-center gap-1.5 text-xs text-[var(--p-status-ok)]">
                  <ShieldCheck class="size-3.5 shrink-0" /> {{ ep.rateLimit }}
                </p>

                <div class="mt-3 grid gap-2.5">
                  <CodeBlock
                    v-if="ep.requestExample"
                    :code="ep.requestExample"
                    language="json"
                    title="Request Body (JSON)"
                  />
                  <CodeBlock
                    v-if="ep.responseExample"
                    :code="ep.responseExample"
                    language="json"
                    title="Response Body (JSON)"
                  />

                  <div class="docs-code-switcher">
                    <div class="docs-lang-tabs" role="tablist" aria-label="请求代码示例语言">
                      <button
                        type="button"
                        role="tab"
                        class="docs-lang-tab"
                        :class="{ 'is-active': getAuthLang(ep.anchorId) === 'curl' }"
                        :aria-selected="getAuthLang(ep.anchorId) === 'curl'"
                        @click="setAuthLang(ep.anchorId, 'curl')"
                      >
                        cURL
                      </button>
                      <button
                        type="button"
                        role="tab"
                        class="docs-lang-tab"
                        :class="{ 'is-active': getAuthLang(ep.anchorId) === 'fetch' }"
                        :aria-selected="getAuthLang(ep.anchorId) === 'fetch'"
                        @click="setAuthLang(ep.anchorId, 'fetch')"
                      >
                        TypeScript (fetch)
                      </button>
                    </div>

                    <CodeBlock
                      v-if="getAuthLang(ep.anchorId) === 'curl'"
                      :code="ep.buildCurl(currentOrigin)"
                      language="bash"
                      title="cURL 示例（自动适配当前域名）"
                    />
                    <CodeBlock
                      v-else
                      :code="ep.buildFetch(currentOrigin)"
                      language="typescript"
                      title="TypeScript (fetch) 示例"
                    />
                  </div>
                </div>
              </div>
            </div>
          </section>
        </article>

        <!-- SECTION: MCP -->
        <article v-else-if="activeSection === 'mcp'" class="docs-article">
          <header class="docs-header">
            <span class="portal-micro">03 / MODEL CONTEXT PROTOCOL &amp; REALTIME SSE</span>
            <h1>MCP &amp; AI Agent 接入指南</h1>
            <p>
              Learning OS 在 <code>{{ currentOrigin }}/mcp</code> 原生提供 Streamable HTTP JSON-RPC 2.0 端点，严禁暴露永久删除或授权变更工具。
            </p>
          </header>

          <section id="mcp-token" class="docs-section">
            <h2>1. 创建作用域令牌</h2>
            <ol class="docs-ol">
              <li>登录工作台后进入 <strong>设置 → AI 连接与 MCP</strong>（<code>/settings/ai-connections</code>）。</li>
              <li>勾选允许访问的 <code>workspaceIds</code> 与最小权限（<code>read</code>、<code>capture</code>、<code>write</code>、<code>organize</code>）。</li>
              <li>复制仅展示一次的 <code>los_mcp_*</code> 明文令牌（服务端数据库仅保存 SHA-256 摘要）。</li>
            </ol>
          </section>

          <section id="mcp-clients" class="docs-section">
            <h2>2. 客户端一键配置模板</h2>
            <div class="grid gap-3">
              <CodeBlock :code="claudeCodeCmd" language="bash" title="Claude Code CLI" />
              <CodeBlock :code="cursorMcpJson" language="json" title="Cursor / Codex / T3 Code (mcp.json)" />
              <CodeBlock :code="mcpJsonRpcSample" language="bash" title="直接调用 JSON-RPC tools/call 示例" />
            </div>
          </section>

          <section id="mcp-skill" class="docs-section">
            <h2>3. 官方 Learning OS Skill（SKILL.md）</h2>
            <p>安装到 Agent 客户端后，Skill 会指导它检索已有知识、增量记录、组织关联和安排复习。</p>
            <div class="docs-table-wrap">
              <table class="docs-table">
                <thead><tr><th>组件</th><th>职责</th></tr></thead>
                <tbody>
                  <tr><td>Learning OS</td><td>存储、组织、可视化</td></tr>
                  <tr><td>MCP</td><td>标准化读写接口</td></tr>
                  <tr><td>Skill</td><td>使用方法和记录规范</td></tr>
                  <tr><td>Agent</td><td>思考、判断、记忆、执行</td></tr>
                </tbody>
              </table>
            </div>
            <div class="grid gap-3 my-4">
              <CodeBlock
                v-for="client in MCP_SKILL_CLIENTS"
                :key="client.value"
                :code="skillInstallCommand(currentOrigin, client)"
                language="bash"
                :title="client.label"
              />
            </div>
            <div class="flex flex-wrap gap-2">
              <button type="button" class="docs-tool-btn" :disabled="skillLoading" :aria-expanded="skillPreview" @click="showSkill('preview')">
                {{ skillPreview ? '收起 SKILL.md' : '在线预览 SKILL.md' }}
              </button>
              <button type="button" class="docs-tool-btn" :disabled="skillLoading" @click="showSkill('copy')">
                <Copy class="size-3.5" /> {{ skillCopied ? '已复制 SKILL.md' : '复制 SKILL.md' }}
              </button>
              <span v-if="skillLoading" role="status">正在加载 SKILL.md…</span>
              <span v-if="skillError" role="alert">{{ skillError }}</span>
            </div>
            <CodeBlock v-if="skillPreview" :code="skillMarkdown" language="markdown" title="SKILL.md" />
          </section>

          <section id="mcp-tools" class="docs-section">
            <h2>4. MCP 工具清单（共 {{ MCP_TOOL_DOCS.length }} 个）</h2>
            <div class="docs-table-wrap">
              <table class="docs-table">
                <thead>
                  <tr>
                    <th>工具名</th>
                    <th>所需权限</th>
                    <th>必填参数</th>
                    <th>说明</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="tool in MCP_TOOL_DOCS" :id="`mcp-tool-${tool.name}`" :key="tool.name">
                    <td><code>{{ tool.name }}</code></td>
                    <td><code>{{ tool.permissions.join(' / ') }}</code></td>
                    <td><code>{{ tool.requiredParams }}</code></td>
                    <td>{{ tool.description }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section id="mcp-sse" class="docs-section">
            <h2>5. SSE 实时事件流</h2>
            <p class="mb-2.5 text-sm text-[var(--p-muted)]">
              任意 Web、桌面端或 MCP 写操作提交事务后，服务端通过 <code>GET /api/v1/workspaces/{workspaceId}/events</code>
              推送 <code>workspace_changed</code> 事件，每 25 秒发送心跳注释保活。
            </p>
            <CodeBlock :code="sseSample" language="bash" title="SSE 订阅与事件格式" />
          </section>
        </article>

        <!-- SECTION: API -->
        <article v-else-if="activeSection === 'api'" class="docs-article">
          <header class="docs-header">
            <span class="portal-micro">04 / INTERACTIVE OPENAPI 3 REFERENCE</span>
            <h1>交互式 REST OpenAPI 接口字典</h1>
            <p>
              实时读取当前后端契约 <code>/api/v1/openapi.json</code>（内存预热缓存 + ETag 协商），支持按模块筛选、查看 JSON 请求/响应负载并切换 cURL / TypeScript (fetch)。
            </p>
          </header>

          <OpenApiExplorer
            :origin="currentOrigin"
            :selected-endpoint-id="selectedOpenApiEndpointId"
          />
        </article>

        <!-- SECTION: SELF-HOSTING -->
        <article v-else class="docs-article">
          <header class="docs-header">
            <span class="portal-micro">05 / LOCAL DEVELOPMENT &amp; SELF-HOSTING</span>
            <h1>本地开发与私有化部署</h1>
            <p>
              以下示例均使用安全占位符（<code>https://learning.example.com</code>），生产部署时请替换为高熵随机密钥与你的私有域名。
            </p>
          </header>

          <section id="deploy-local" class="docs-section">
            <h2>1. 本地开发与桌面端构建</h2>
            <CodeBlock :code="localDevCommands" language="bash" title="开发与构建命令" />
          </section>

          <section id="deploy-env" class="docs-section">
            <h2>2. 生产 Docker Compose 关键环境变量</h2>
            <div class="docs-table-wrap">
              <table class="docs-table">
                <thead>
                  <tr>
                    <th>环境变量</th>
                    <th>级别</th>
                    <th>安全占位示例</th>
                    <th>说明</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="env in SELF_HOSTING_ENV_VARS" :key="env.name">
                    <td><code>{{ env.name }}</code></td>
                    <td>{{ env.required }}</td>
                    <td><code>{{ env.example }}</code></td>
                    <td>{{ env.description }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section id="deploy-flyway" class="docs-section">
            <h2>3. Flyway 数据库迁移约定</h2>
            <ul class="docs-ul">
              <li>历史迁移脚本 <code>V001..V009</code> 受 SHA-256 校验和保护，严禁原地修改。</li>
              <li>生产环境默认关闭应用启动自动迁移（<code>FLYWAY_ENABLED=false</code>），推荐通过 Session Pooler（5432）或直连执行受控迁移，运行时连接走 Transaction Pooler（6543, <code>prepareThreshold=0</code>）。</li>
            </ul>
          </section>

          <section id="deploy-desktop-downloads" class="docs-section">
            <h2>4. 预编译桌面客户端安装包</h2>
            <div class="portal-panel docs-desktop-card">
              <div class="space-y-1">
                <span class="portal-micro">GITHUB RELEASES · MACOS &amp; WINDOWS</span>
                <p class="text-sm text-[var(--p-muted)]">
                  直接下载由 GitHub Actions 云端签发的最新安装包：支持 <code>⌘/Ctrl+Shift+Space</code> 全局悬浮 Quick Capture 与 <code>⌘K</code> 全局全文搜索。
                </p>
              </div>
              <div class="docs-desktop-btns">
                <a
                  :href="DESKTOP_RELEASE_URL"
                  target="_blank"
                  rel="noopener noreferrer"
                  class="portal-btn-primary"
                >
                  <Download class="size-4" /> 下载 macOS (.dmg)
                </a>
                <a
                  :href="DESKTOP_RELEASE_URL"
                  target="_blank"
                  rel="noopener noreferrer"
                  class="portal-btn-secondary"
                >
                  <Monitor class="size-4" /> 下载 Windows (.msi / .exe)
                </a>
              </div>
            </div>
          </section>
        </article>

        <!-- CHAPTER PAGINATION -->
        <nav class="docs-pager" aria-label="章节翻页导航">
          <button
            v-if="prevSection"
            type="button"
            class="portal-card docs-pager-card"
            @pointermove="moveSpotlight"
            @click="goSection(prevSection.id)"
          >
            <span class="docs-pager-kicker"><ArrowLeft class="size-3.5" /> 上一章</span>
            <strong>{{ prevSection.shortLabel }}</strong>
          </button>
          <div v-else />

          <button
            v-if="nextSection"
            type="button"
            class="portal-card docs-pager-card docs-pager-next"
            @pointermove="moveSpotlight"
            @click="goSection(nextSection.id)"
          >
            <span class="docs-pager-kicker">下一章 <ArrowRight class="size-3.5" /></span>
            <strong>{{ nextSection.shortLabel }}</strong>
          </button>
        </nav>
      </main>

      <!-- RIGHT TOC & TOOLBOX (>= 1180px) -->
      <aside class="docs-toc" aria-label="本页目录与快捷工具">
        <div class="docs-toc-block">
          <p class="docs-toc-heading">本页目录（On This Page）</p>
          <ul class="docs-toc-list">
            <li v-for="entry in activeToc" :key="entry.id">
              <button type="button" class="docs-toc-link" @click="scrollToAnchor(entry.id)">
                {{ entry.label }}
              </button>
            </li>
          </ul>
        </div>

        <div class="portal-panel docs-toolbox">
          <p class="docs-toc-heading">快捷工具箱</p>
          <button type="button" class="docs-tool-btn" @click="copyToolboxUrl('api')">
            <Check v-if="copiedToolboxKey === 'api'" class="size-3.5 text-[var(--p-status-ok)]" />
            <Copy v-else class="size-3.5" />
            <span>{{ copiedToolboxKey === 'api' ? '已复制 API Base URL' : '复制 API Base URL' }}</span>
          </button>
          <button type="button" class="docs-tool-btn" @click="copyToolboxUrl('mcp')">
            <Check v-if="copiedToolboxKey === 'mcp'" class="size-3.5 text-[var(--p-status-ok)]" />
            <Copy v-else class="size-3.5" />
            <span>{{ copiedToolboxKey === 'mcp' ? '已复制 MCP Endpoint' : '复制 MCP Endpoint' }}</span>
          </button>
          <a
            :href="`${currentOrigin}/api/v1/openapi.json`"
            download="learning-os-openapi.json"
            class="docs-tool-btn"
          >
            <Download class="size-3.5" />
            <span>下载 openapi.json</span>
          </a>
        </div>
      </aside>
    </div>

    <PortalFooter />
  </div>
</template>

<style scoped>
.docs-portal-shell {
  --bg-app: var(--p-bg);
  --bg-surface: var(--p-surface);
  --bg-surface-subtle: var(--p-surface-elevated);
  --bg-surface-hover: var(--p-glass-hover);
  --border-subtle: var(--p-line);
  --border-strong: var(--p-line-strong);
  --text-primary: var(--p-text);
  --text-secondary: var(--p-muted);
  --text-muted: var(--p-faint);
  --accent: var(--p-text);
  --accent-soft: var(--p-glass-hover);
}

/* GLOBAL SEARCH IN PORTAL TOPBAR */
.docs-desktop-card {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 20px;
}

.docs-desktop-btns {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  flex-shrink: 0;
}

.docs-search-wrap {
  position: relative;
  width: min(420px, 40vw);
}

.docs-search {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 11px;
  min-height: 36px;
  border-radius: 9px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.docs-search:focus-within {
  border-color: var(--p-muted);
  box-shadow: 0 0 0 3px var(--p-line);
}

.docs-search-input {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--p-text);
  font-size: 12.5px;
  outline: none;
}

.docs-search-kbd {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  flex-shrink: 0;
}

.docs-search-kbd kbd {
  padding: 1px 5px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-faint);
}

.docs-search-dropdown {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: 0;
  max-height: 26rem;
  overflow-y: auto;
  padding: 8px;
  border-radius: 13px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface-elevated);
  box-shadow: var(--p-inset), 0 24px 60px var(--p-shadow);
  z-index: 40;
}

.docs-search-empty {
  padding: 16px;
  text-align: center;
  font-size: 12.5px;
  color: var(--p-muted);
}

.docs-search-group + .docs-search-group {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--p-line);
}

.docs-search-group-label {
  padding: 4px 8px;
  font-family: var(--p-mono);
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  color: var(--p-faint);
}

.docs-search-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.docs-search-item:hover,
.docs-search-item.is-active {
  background: var(--p-glass-hover);
}

.docs-search-item-title {
  font-family: var(--p-mono);
  font-size: 12px;
  font-weight: 600;
  color: var(--p-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.docs-search-item-sub {
  margin-top: 2px;
  font-size: 11.5px;
  color: var(--p-muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.docs-search-item-badge {
  padding: 2px 7px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 10px;
  color: var(--p-muted);
  flex-shrink: 0;
}

/* 3-COLUMN LAYOUT */
.docs-layout {
  width: min(1320px, calc(100% - 48px));
  margin-inline: auto;
  flex: 1;
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr) 224px;
  gap: 32px;
  padding: 32px 0 64px;
}

.docs-sidebar {
  position: sticky;
  top: 96px;
  align-self: start;
  display: grid;
  gap: 14px;
}

.docs-nav-group {
  display: grid;
  gap: 4px;
}

.docs-nav-heading {
  padding-inline: 10px;
  font-family: var(--p-mono);
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  color: var(--p-faint);
}

.docs-nav-item {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 8px 11px;
  border-radius: 8px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--p-muted);
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: background 0.16s, color 0.16s, border-color 0.16s;
}

.docs-nav-item:hover {
  background: var(--p-glass-hover);
  color: var(--p-text);
}

.docs-nav-item.is-active {
  background: var(--p-surface-elevated);
  border-color: var(--p-line-strong);
  color: var(--p-text);
  font-weight: 580;
  box-shadow: var(--p-inset);
}

.docs-main {
  min-width: 0;
}

.docs-article {
  display: grid;
  gap: 32px;
}

.docs-header h1 {
  margin-top: 8px;
  font-size: clamp(24px, 3vw, 34px);
  font-weight: 680;
  letter-spacing: -0.03em;
}

.docs-header p {
  margin-top: 10px;
  font-size: 14px;
  line-height: 1.72;
  color: var(--p-muted);
}

.docs-callout {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 15px 18px;
  font-size: 13px;
  line-height: 1.65;
}

.docs-callout p {
  margin-top: 4px;
  color: var(--p-muted);
}

.docs-section {
  scroll-margin-top: 96px;
}

.docs-section h2 {
  margin-bottom: 14px;
  font-size: 18px;
  font-weight: 620;
  letter-spacing: -0.02em;
}

.docs-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.docs-card {
  padding: 18px 20px;
}

.docs-card h3 {
  font-size: 14.5px;
  font-weight: 600;
}

.docs-card p {
  margin-top: 7px;
  font-size: 13px;
  line-height: 1.65;
  color: var(--p-muted);
}

.docs-flow {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
  padding: 13px 16px;
  border-radius: 11px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-family: var(--p-mono);
  font-size: 12px;
  color: var(--p-faint);
}

.docs-flow span {
  padding: 3px 9px;
  border-radius: 6px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  color: var(--p-text);
  font-weight: 600;
}

.docs-ul,
.docs-ol {
  margin-top: 14px;
  padding-left: 20px;
  display: grid;
  gap: 7px;
  font-size: 13.5px;
  line-height: 1.68;
  color: var(--p-muted);
}

.docs-quick-links {
  display: grid;
  gap: 10px;
}

.docs-quick-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  text-align: left;
  cursor: pointer;
}

.docs-quick-card strong {
  display: block;
  font-size: 14px;
  color: var(--p-text);
}

.docs-quick-card span {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  color: var(--p-muted);
}

.docs-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--p-line);
  border-radius: 12px;
  background: var(--p-surface);
}

.docs-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12.5px;
}

.docs-table th,
.docs-table td {
  padding: 10px 13px;
  border-bottom: 1px solid var(--p-line);
  text-align: left;
  vertical-align: top;
}

.docs-table tr:last-child td {
  border-bottom: 0;
}

.docs-table th {
  font-weight: 600;
  color: var(--p-faint);
  background: var(--p-glass);
}

.docs-table code,
.docs-article p code,
.docs-ul code,
.docs-ol code {
  padding: 1px 6px;
  border-radius: 5px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
  font-family: var(--p-mono);
  font-size: 11.5px;
}

.docs-endpoint-stack {
  display: grid;
  gap: 16px;
}

.docs-endpoint-card {
  padding: 18px 20px;
  scroll-margin-top: 96px;
}

.docs-endpoint-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 9px;
}

.docs-method {
  min-width: 56px;
  text-align: center;
  padding: 2px 7px;
  border-radius: 6px;
  font-family: var(--p-mono);
  font-size: 10.5px;
  font-weight: 700;
}

.docs-method--get { background: color-mix(in srgb, var(--p-status-info) 14%, transparent); color: var(--p-status-info); }
.docs-method--post { background: color-mix(in srgb, var(--p-status-ok) 14%, transparent); color: var(--p-status-ok); }
.docs-method--patch { background: color-mix(in srgb, var(--p-status-warn) 14%, transparent); color: var(--p-status-warn); }
.docs-method--delete { background: color-mix(in srgb, var(--p-status-danger) 14%, transparent); color: var(--p-status-danger); }

.docs-endpoint-path {
  font-family: var(--p-mono);
  font-size: 13px;
  font-weight: 600;
}

.docs-auth-pill {
  margin-left: auto;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  font-size: 11px;
  color: var(--p-muted);
}

.docs-code-switcher {
  display: grid;
  gap: 8px;
}

.docs-lang-tabs {
  display: inline-flex;
  justify-self: start;
  padding: 3px;
  border-radius: 8px;
  border: 1px solid var(--p-line);
  background: var(--p-bg);
}

.docs-lang-tab {
  padding: 4px 10px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--p-muted);
  font-size: 11.5px;
  font-weight: 560;
  cursor: pointer;
}

.docs-lang-tab.is-active {
  background: var(--p-surface-elevated);
  color: var(--p-text);
  box-shadow: var(--p-inset);
}

/* CHAPTER PAGER */
.docs-pager {
  margin-top: 40px;
  padding-top: 24px;
  border-top: 1px solid var(--p-line);
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.docs-pager-card {
  display: grid;
  gap: 4px;
  padding: 15px 18px;
  text-align: left;
  cursor: pointer;
}

.docs-pager-next {
  text-align: right;
  justify-items: end;
}

.docs-pager-kicker {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--p-faint);
}

.docs-pager-card strong {
  font-size: 14px;
  color: var(--p-text);
}

/* RIGHT TOC */
.docs-toc {
  position: sticky;
  top: 96px;
  align-self: start;
  display: grid;
  gap: 20px;
}

.docs-toc-heading {
  margin-bottom: 8px;
  font-family: var(--p-mono);
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  color: var(--p-faint);
}

.docs-toc-list {
  list-style: none;
  margin: 0;
  padding: 0 0 0 12px;
  border-left: 1px solid var(--p-line);
  display: grid;
  gap: 6px;
}

.docs-toc-link {
  padding: 2px 0;
  border: 0;
  background: transparent;
  color: var(--p-muted);
  font-size: 12px;
  text-align: left;
  cursor: pointer;
}

.docs-toc-link:hover {
  color: var(--p-text);
}

.docs-toolbox {
  padding: 14px;
  display: grid;
  gap: 7px;
}

.docs-tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  width: 100%;
  padding: 7px 10px;
  border-radius: 7px;
  border: 1px solid var(--p-line);
  background: var(--p-surface);
  color: var(--p-muted);
  font-size: 11.5px;
  text-decoration: none;
  cursor: pointer;
  transition: border-color 0.16s, color 0.16s;
}

.docs-tool-btn:hover {
  border-color: var(--p-line-strong);
  color: var(--p-text);
}

@media (max-width: 1179px) {
  .docs-layout {
    grid-template-columns: 210px minmax(0, 1fr);
  }
  .docs-toc {
    display: none;
  }
}

@media (max-width: 860px) {
  .docs-layout {
    grid-template-columns: minmax(0, 1fr);
    gap: 16px;
  }
  .docs-sidebar {
    position: static;
    display: flex;
    flex-wrap: nowrap;
    gap: 6px;
    overflow-x: auto;
    padding-bottom: 6px;
    scrollbar-width: thin;
  }
  .docs-nav-group {
    flex: 0 0 auto;
    margin: 0;
  }
  .docs-nav-heading {
    display: none;
  }
  .docs-nav-item {
    white-space: nowrap;
    padding: 6px 10px;
    border: 1px solid var(--p-line);
    background: var(--p-surface);
  }
  .docs-grid-2,
  .docs-pager {
    grid-template-columns: minmax(0, 1fr);
  }
  .docs-search-wrap {
    width: 100%;
    max-width: 240px;
  }
  .docs-search-kbd {
    display: none;
  }
}
</style>
