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
  Layers,
  Moon,
  Search,
  Server,
  ShieldCheck,
  Sun,
} from 'lucide-vue-next'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { fetchPublicOpenApi, getCachedPublicOpenApi, type OpenApiDocument } from '@/api/openapi'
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
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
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

  // 1. Sections & Anchors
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

  // 2. Auth endpoints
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

  // 3. OpenAPI endpoints
  const oaHits = openApiSearchItems.value
    .filter((item) => `${item.title} ${item.subtitle} ${item.badge ?? ''}`.toLowerCase().includes(q))
    .slice(0, 8)
  if (oaHits.length) groups.push({ label: 'OpenAPI REST 接口', items: oaHits })

  // 4. MCP Tools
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

  // 5. Env Vars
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

// Right-column quick toolbox copy helpers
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
  <div class="docs-shell">
    <header class="docs-topbar">
      <div class="docs-topbar-inner">
        <div class="flex items-center gap-3">
          <RouterLink to="/welcome" class="docs-brand">
            <span class="docs-brand-mark" aria-hidden="true"><Layers class="size-4" /></span>
            <span>Learning OS</span>
          </RouterLink>
          <span class="docs-badge">Docs</span>
        </div>

        <!-- GLOBAL INSTANT SEARCH -->
        <div ref="search-wrap" class="docs-search-wrap">
          <div class="docs-search">
            <Search class="size-3.5 shrink-0 text-[var(--text-muted)]" aria-hidden="true" />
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

        <div class="flex items-center gap-2">
          <button
            type="button"
            class="docs-icon-btn"
            :aria-label="isDark ? '切换为浅色主题' : '切换为深色主题'"
            @click="toggleTheme"
          >
            <Sun v-if="isDark" class="size-4" />
            <Moon v-else class="size-4" />
          </button>

          <RouterLink v-if="isUnlocked" to="/" class="docs-cta-btn">
            <ArrowLeft class="size-3.5" /> 返回工作台
          </RouterLink>
          <template v-else>
            <RouterLink to="/login" class="docs-ghost-btn">登录</RouterLink>
            <RouterLink to="/register" class="docs-cta-btn">注册</RouterLink>
          </template>
        </div>
      </div>
    </header>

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
            <span class="docs-kicker">Architecture &amp; Quick Start</span>
            <h1>Learning OS V3.2 架构总览</h1>
            <p>
              Learning OS 是面向个人长期学习与 AI Agent 协作的知识任务操作系统。系统采用
              <strong>Spring Boot 3.4 模块化单体</strong> + <strong>PostgreSQL 16 (Flyway V001..V008)</strong> +
              <strong>Vue 3 / TanStack Query</strong> + <strong>Tauri v2 轻量桌面端</strong>。
            </p>
          </header>

          <div class="docs-callout docs-callout-info">
            <Info class="size-4 shrink-0 text-[var(--accent)]" aria-hidden="true" />
            <div>
              <strong>V3.2 极速架构升级</strong>
              <p>
                后端 <code>GET /api/v1/bootstrap</code> 采用受控并发查库（单次 RTT 并行聚合树、收件箱、视图、状态、默认任务与周期），前端配合本地轻量快照实现 0ms 首帧直出与悬停数据预取。
              </p>
            </div>
          </div>

          <section id="overview-architecture" class="docs-section">
            <h2>1. 系统架构全景</h2>
            <div class="docs-grid-2">
              <div class="docs-card">
                <h3>后端 10 大业务模块 + common</h3>
                <p>
                  <code>activity</code>、<code>graph</code>（严格只读）、<code>identity</code>、<code>integration</code>、
                  <code>knowledge</code>、<code>mcp</code>、<code>planning</code>、<code>task</code>、<code>workflow</code>、<code>workspace</code>
                  严格按包隔离，跨模块统一经 <code>.api.</code> 接口通信，由架构单测自动守护。
                </p>
              </div>
              <div class="docs-card">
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
              <button type="button" class="docs-quick-card" @click="goSection('auth')">
                <KeyRound class="size-4 text-[var(--accent)]" />
                <div>
                  <strong>注册、登录与会话安全接口</strong>
                  <span>查看 /auth/register、/auth/login、/auth/refresh 的 cURL &amp; TypeScript 示例</span>
                </div>
              </button>
              <button type="button" class="docs-quick-card" @click="goSection('mcp')">
                <Cpu class="size-4 text-[var(--accent)]" />
                <div>
                  <strong>MCP &amp; AI Agent 接入指南</strong>
                  <span>一键复制 Claude Code / Cursor / Codex 配置与 25 个 MCP 工具清单</span>
                </div>
              </button>
              <button type="button" class="docs-quick-card" @click="goSection('api')">
                <FileCode2 class="size-4 text-[var(--accent)]" />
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
            <span class="docs-kicker">Authentication &amp; Session Security</span>
            <h1>注册、登录与会话安全接口</h1>
            <p>
              Learning OS 采用标准 <code>HS256</code> Access JWT（默认 15 分钟）+ 数据库可吊销 Refresh Session（默认 30
              天）双令牌体系，支持浏览器 Cookie、原生 Bearer JWT 与 AI Agent 令牌三通道严格隔离。
            </p>
          </header>

          <div class="docs-callout docs-callout-security">
            <ShieldCheck class="size-4 shrink-0 text-[var(--status-green)]" aria-hidden="true" />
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
                class="docs-endpoint-card"
              >
                <div class="docs-endpoint-head">
                  <span class="docs-method" :class="`docs-method--${ep.method.toLowerCase()}`">{{ ep.method }}</span>
                  <code class="docs-endpoint-path">{{ ep.path }}</code>
                  <span class="docs-auth-pill">{{ ep.auth }}</span>
                </div>
                <p class="mt-2 text-sm font-medium text-[var(--text-primary)]">{{ ep.summary }}</p>
                <p class="mt-1 text-xs leading-relaxed text-[var(--text-secondary)]">{{ ep.notes }}</p>
                <p v-if="ep.rateLimit" class="mt-1.5 flex items-center gap-1.5 text-xs text-[var(--accent)]">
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
            <span class="docs-kicker">Model Context Protocol &amp; Realtime SSE</span>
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

          <section id="mcp-tools" class="docs-section">
            <h2>3. 已暴露 MCP 工具清单（共 {{ MCP_TOOL_DOCS.length }} 个）</h2>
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
            <h2>4. SSE 实时事件流</h2>
            <p class="mb-2.5 text-sm text-[var(--text-secondary)]">
              任意 Web、桌面端或 MCP 写操作提交事务后，服务端通过 <code>GET /api/v1/workspaces/{workspaceId}/events</code>
              推送 <code>workspace_changed</code> 事件，每 25 秒发送心跳注释保活。
            </p>
            <CodeBlock :code="sseSample" language="bash" title="SSE 订阅与事件格式" />
          </section>
        </article>

        <!-- SECTION: API -->
        <article v-else-if="activeSection === 'api'" class="docs-article">
          <header class="docs-header">
            <span class="docs-kicker">Interactive OpenAPI 3 Reference</span>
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
            <span class="docs-kicker">Local Development &amp; Self-Hosting</span>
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
              <li>历史迁移脚本 <code>V001..V008</code> 受 SHA-256 校验和保护，严禁原地修改。</li>
              <li>生产环境默认关闭应用启动自动迁移（<code>FLYWAY_ENABLED=false</code>），推荐通过 Session Pooler（5432）或直连执行受控迁移，运行时连接走 Transaction Pooler（6543, <code>prepareThreshold=0</code>）。</li>
            </ul>
          </section>
        </article>

        <!-- CHAPTER PAGINATION -->
        <nav class="docs-pager" aria-label="章节翻页导航">
          <button
            v-if="prevSection"
            type="button"
            class="docs-pager-card"
            @click="goSection(prevSection.id)"
          >
            <span class="docs-pager-kicker"><ArrowLeft class="size-3.5" /> 上一章</span>
            <strong>{{ prevSection.shortLabel }}</strong>
          </button>
          <div v-else />

          <button
            v-if="nextSection"
            type="button"
            class="docs-pager-card docs-pager-next"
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

        <div class="docs-toolbox">
          <p class="docs-toc-heading">快捷工具箱</p>
          <button type="button" class="docs-tool-btn" @click="copyToolboxUrl('api')">
            <Check v-if="copiedToolboxKey === 'api'" class="size-3.5 text-[var(--status-green)]" />
            <Copy v-else class="size-3.5" />
            <span>{{ copiedToolboxKey === 'api' ? '已复制 API Base URL' : '复制 API Base URL' }}</span>
          </button>
          <button type="button" class="docs-tool-btn" @click="copyToolboxUrl('mcp')">
            <Check v-if="copiedToolboxKey === 'mcp'" class="size-3.5 text-[var(--status-green)]" />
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
  </div>
</template>

<style scoped>
.docs-shell {
  min-height: 100%;
  background: var(--bg-app);
  color: var(--text-primary);
}

.docs-topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  border-bottom: 1px solid var(--border-subtle);
  background: color-mix(in srgb, var(--bg-app) 88%, transparent);
  backdrop-filter: blur(12px);
}

.docs-topbar-inner {
  width: min(1340px, calc(100% - 2rem));
  margin-inline: auto;
  min-height: 3.6rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.docs-brand {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  font-weight: 650;
  color: var(--text-primary);
  text-decoration: none;
}

.docs-brand-mark {
  display: grid;
  place-items: center;
  width: 1.75rem;
  height: 1.75rem;
  border-radius: 7px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface);
  color: var(--accent);
}

.docs-badge {
  padding: 0.1rem 0.45rem;
  border-radius: 6px;
  background: var(--accent-soft);
  color: var(--accent);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.72rem;
  font-weight: 600;
}

/* GLOBAL SEARCH */
.docs-search-wrap {
  position: relative;
  flex: 0 1 420px;
}

.docs-search {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  padding: 0 0.65rem;
  min-height: 2.2rem;
  border-radius: 9px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  transition: border-color 0.15s ease;
}

.docs-search:focus-within {
  border-color: var(--accent);
}

.docs-search-input {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--text-primary);
  font-size: 0.81rem;
  outline: none;
}

.docs-search-kbd {
  display: inline-flex;
  align-items: center;
  gap: 0.2rem;
  flex-shrink: 0;
}

.docs-search-kbd kbd {
  padding: 0.08rem 0.34rem;
  border-radius: 5px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.66rem;
  color: var(--text-muted);
}

.docs-search-dropdown {
  position: absolute;
  top: calc(100% + 0.45rem);
  left: 0;
  right: 0;
  max-height: 26rem;
  overflow-y: auto;
  padding: 0.45rem;
  border-radius: 12px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface);
  box-shadow: 0 22px 54px rgba(0, 0, 0, 0.22);
  z-index: 40;
}

.docs-search-empty {
  padding: 1rem;
  text-align: center;
  font-size: 0.8rem;
  color: var(--text-muted);
}

.docs-search-group + .docs-search-group {
  margin-top: 0.45rem;
  padding-top: 0.45rem;
  border-top: 1px solid var(--border-subtle);
}

.docs-search-group-label {
  padding: 0.25rem 0.5rem;
  font-size: 0.68rem;
  font-weight: 650;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.docs-search-item {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 0.6rem;
  padding: 0.46rem 0.55rem;
  border: 0;
  border-radius: 8px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.docs-search-item:hover,
.docs-search-item.is-active {
  background: var(--accent-soft);
}

.docs-search-item-title {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.docs-search-item-sub {
  margin-top: 0.1rem;
  font-size: 0.73rem;
  color: var(--text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.docs-search-item-badge {
  padding: 0.1rem 0.42rem;
  border-radius: 5px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-size: 0.66rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.docs-icon-btn {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  cursor: pointer;
}

.docs-cta-btn,
.docs-ghost-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.4rem 0.78rem;
  border-radius: 8px;
  font-size: 0.8rem;
  font-weight: 560;
  text-decoration: none;
}

.docs-cta-btn {
  background: var(--accent-button);
  color: #ffffff;
}

.docs-ghost-btn {
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
}

/* 3-COLUMN LAYOUT */
.docs-layout {
  width: min(1340px, calc(100% - 2rem));
  margin-inline: auto;
  display: grid;
  grid-template-columns: 230px minmax(0, 1fr) 230px;
  gap: 2rem;
  padding: 1.85rem 0 4.5rem;
}

.docs-sidebar {
  position: sticky;
  top: 4.8rem;
  align-self: start;
  display: grid;
  gap: 0.85rem;
}

.docs-nav-group {
  display: grid;
  gap: 0.25rem;
}

.docs-nav-heading {
  padding-inline: 0.65rem;
  font-size: 0.7rem;
  font-weight: 650;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.docs-nav-item {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  width: 100%;
  padding: 0.5rem 0.68rem;
  border-radius: 8px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.83rem;
  text-align: left;
  cursor: pointer;
}

.docs-nav-item:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.docs-nav-item.is-active {
  background: var(--accent-soft);
  border-color: color-mix(in srgb, var(--accent) 30%, transparent);
  color: var(--accent);
  font-weight: 580;
}

.docs-main {
  min-width: 0;
}

.docs-article {
  display: grid;
  gap: 2rem;
}

.docs-header h1 {
  margin-top: 0.35rem;
  font-size: clamp(1.6rem, 3vw, 2.15rem);
  font-weight: 710;
  letter-spacing: -0.03em;
}

.docs-header p {
  margin-top: 0.65rem;
  font-size: 0.93rem;
  line-height: 1.7;
  color: var(--text-secondary);
}

.docs-kicker {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 600;
  color: var(--accent);
}

.docs-callout {
  display: flex;
  align-items: flex-start;
  gap: 0.7rem;
  padding: 0.9rem 1rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.83rem;
  line-height: 1.6;
}

.docs-callout-info {
  border-color: color-mix(in srgb, var(--accent) 32%, var(--border-subtle));
  background: color-mix(in srgb, var(--accent-soft) 50%, var(--bg-surface));
}

.docs-callout-security {
  border-color: color-mix(in srgb, var(--status-green) 35%, var(--border-subtle));
  background: color-mix(in srgb, var(--status-green) 8%, var(--bg-surface));
}

.docs-callout p {
  margin-top: 0.25rem;
  color: var(--text-secondary);
}

.docs-section {
  scroll-margin-top: 4.8rem;
}

.docs-section h2 {
  margin-bottom: 0.85rem;
  font-size: 1.15rem;
  font-weight: 660;
  letter-spacing: -0.02em;
}

.docs-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
}

.docs-card {
  padding: 1rem 1.1rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.docs-card h3 {
  font-size: 0.92rem;
  font-weight: 630;
}

.docs-card p {
  margin-top: 0.4rem;
  font-size: 0.83rem;
  line-height: 1.62;
  color: var(--text-secondary);
}

.docs-flow {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.45rem;
  padding: 0.8rem 1rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
  color: var(--text-muted);
}

.docs-flow span {
  padding: 0.2rem 0.55rem;
  border-radius: 6px;
  background: var(--bg-surface-subtle);
  color: var(--text-primary);
  font-weight: 600;
}

.docs-ul,
.docs-ol {
  margin-top: 0.85rem;
  padding-left: 1.25rem;
  display: grid;
  gap: 0.45rem;
  font-size: 0.86rem;
  line-height: 1.64;
  color: var(--text-secondary);
}

.docs-quick-links {
  display: grid;
  gap: 0.6rem;
}

.docs-quick-card {
  display: flex;
  align-items: center;
  gap: 0.8rem;
  padding: 0.85rem 1rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  text-align: left;
  cursor: pointer;
}

.docs-quick-card:hover {
  border-color: var(--border-strong);
  background: var(--bg-surface-hover);
}

.docs-quick-card strong {
  display: block;
  font-size: 0.88rem;
  color: var(--text-primary);
}

.docs-quick-card span {
  display: block;
  margin-top: 0.15rem;
  font-size: 0.78rem;
  color: var(--text-muted);
}

.docs-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--border-subtle);
  border-radius: 10px;
  background: var(--bg-surface);
}

.docs-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.81rem;
}

.docs-table th,
.docs-table td {
  padding: 0.62rem 0.78rem;
  border-bottom: 1px solid var(--border-subtle);
  text-align: left;
  vertical-align: top;
}

.docs-table tr:last-child td {
  border-bottom: 0;
}

.docs-table th {
  font-weight: 600;
  color: var(--text-muted);
  background: var(--bg-surface-subtle);
}

.docs-table code,
.docs-article p code,
.docs-ul code,
.docs-ol code {
  padding: 0.08rem 0.35rem;
  border-radius: 5px;
  background: var(--bg-surface-subtle);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.76rem;
}

.docs-endpoint-stack {
  display: grid;
  gap: 1rem;
}

.docs-endpoint-card {
  padding: 1.05rem 1.15rem;
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  scroll-margin-top: 4.8rem;
}

.docs-endpoint-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.55rem;
}

.docs-method {
  min-width: 3.6rem;
  text-align: center;
  padding: 0.14rem 0.42rem;
  border-radius: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.7rem;
  font-weight: 700;
}

.docs-method--get { background: color-mix(in srgb, var(--status-blue) 16%, transparent); color: var(--status-blue); }
.docs-method--post { background: color-mix(in srgb, var(--status-green) 16%, transparent); color: var(--status-green); }
.docs-method--patch { background: color-mix(in srgb, var(--status-yellow) 16%, transparent); color: var(--status-yellow); }
.docs-method--delete { background: color-mix(in srgb, #ef4444 16%, transparent); color: #ef4444; }

.docs-endpoint-path {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.84rem;
  font-weight: 600;
}

.docs-auth-pill {
  margin-left: auto;
  padding: 0.12rem 0.48rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-size: 0.7rem;
  color: var(--text-muted);
}

.docs-code-switcher {
  display: grid;
  gap: 0.45rem;
}

.docs-lang-tabs {
  display: inline-flex;
  justify-self: start;
  padding: 0.16rem;
  border-radius: 7px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.docs-lang-tab {
  padding: 0.22rem 0.6rem;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-muted);
  font-size: 0.73rem;
  font-weight: 560;
  cursor: pointer;
}

.docs-lang-tab.is-active {
  background: var(--bg-surface);
  color: var(--accent);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.08);
}

/* CHAPTER PAGER */
.docs-pager {
  margin-top: 2.5rem;
  padding-top: 1.5rem;
  border-top: 1px solid var(--border-subtle);
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0.85rem;
}

.docs-pager-card {
  display: grid;
  gap: 0.25rem;
  padding: 0.9rem 1.05rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  text-align: left;
  cursor: pointer;
  transition: border-color 0.15s ease, background-color 0.15s ease;
}

.docs-pager-card:hover {
  border-color: var(--border-strong);
  background: var(--bg-surface-hover);
}

.docs-pager-next {
  text-align: right;
  justify-items: end;
}

.docs-pager-kicker {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  font-size: 0.74rem;
  color: var(--text-muted);
}

.docs-pager-card strong {
  font-size: 0.9rem;
  color: var(--text-primary);
}

/* RIGHT TOC */
.docs-toc {
  position: sticky;
  top: 4.8rem;
  align-self: start;
  display: grid;
  gap: 1.25rem;
}

.docs-toc-heading {
  margin-bottom: 0.5rem;
  font-size: 0.71rem;
  font-weight: 650;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.docs-toc-list {
  list-style: none;
  margin: 0;
  padding: 0 0 0 0.75rem;
  border-left: 1px solid var(--border-subtle);
  display: grid;
  gap: 0.35rem;
}

.docs-toc-link {
  padding: 0.12rem 0;
  border: 0;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.77rem;
  text-align: left;
  cursor: pointer;
}

.docs-toc-link:hover {
  color: var(--accent);
}

.docs-toolbox {
  padding: 0.85rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  display: grid;
  gap: 0.45rem;
}

.docs-tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.45rem;
  width: 100%;
  padding: 0.42rem 0.6rem;
  border-radius: 7px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  color: var(--text-secondary);
  font-size: 0.74rem;
  text-decoration: none;
  cursor: pointer;
}

.docs-tool-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}

@media (max-width: 1179px) {
  .docs-layout {
    grid-template-columns: 220px minmax(0, 1fr);
  }
  .docs-toc {
    display: none;
  }
}

@media (max-width: 860px) {
  .docs-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .docs-sidebar {
    position: static;
  }
  .docs-grid-2,
  .docs-pager {
    grid-template-columns: minmax(0, 1fr);
  }
  .docs-search-kbd {
    display: none;
  }
}
</style>
