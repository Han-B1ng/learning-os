<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  ArrowLeft,
  BookOpen,
  Cpu,
  FileCode2,
  KeyRound,
  Layers,
  Moon,
  Search,
  Server,
  ShieldCheck,
  Sun,
} from 'lucide-vue-next'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import CodeBlock from '@/modules/docs/CodeBlock.vue'
import OpenApiExplorer from '@/modules/docs/OpenApiExplorer.vue'
import {
  AUTH_ENDPOINT_DOCS,
  DOCS_NAV_ITEMS,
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

const searchQuery = ref('')

const filteredNavItems = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  if (!q) return DOCS_NAV_ITEMS
  return DOCS_NAV_ITEMS.filter(
    (item) =>
      item.title.toLowerCase().includes(q) ||
      item.description.toLowerCase().includes(q) ||
      item.keywords.some((kw) => kw.toLowerCase().includes(q)),
  )
})

const sectionIcons: Record<DocsSectionId, typeof BookOpen> = {
  overview: BookOpen,
  auth: KeyRound,
  mcp: Cpu,
  api: FileCode2,
  'self-hosting': Server,
}

function goSection(id: DocsSectionId) {
  void router.push(id === 'overview' ? '/docs' : `/docs/${id}`)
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

        <div class="docs-search">
          <Search class="size-3.5 text-[var(--text-muted)]" aria-hidden="true" />
          <input
            v-model="searchQuery"
            type="search"
            class="docs-search-input"
            placeholder="过滤文档章节或接口关键字…"
            aria-label="搜索开发者文档"
          />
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
      <aside class="docs-sidebar" aria-label="文档目录">
        <p class="docs-nav-heading">开发者指南</p>
        <nav class="docs-nav-list">
          <button
            v-for="item in filteredNavItems"
            :key="item.id"
            type="button"
            class="docs-nav-item"
            :class="{ 'is-active': activeSection === item.id }"
            :aria-current="activeSection === item.id ? 'page' : undefined"
            @click="goSection(item.id)"
          >
            <component :is="sectionIcons[item.id]" class="size-4 shrink-0" />
            <span class="truncate">{{ item.shortLabel }}</span>
          </button>
        </nav>

        <div class="docs-sidebar-card">
          <p class="text-xs font-semibold text-[var(--text-primary)]">OpenAPI 3 契约</p>
          <p class="mt-1 text-xs leading-relaxed text-[var(--text-muted)]">
            直接导入 Apifox / Postman：
          </p>
          <code class="mt-1.5 block truncate font-mono text-[11px] text-[var(--accent)]">
            {{ currentOrigin }}/api/v1/openapi.json
          </code>
        </div>
      </aside>

      <main class="docs-main">
        <!-- SECTION: OVERVIEW -->
        <article v-if="activeSection === 'overview'" class="docs-article">
          <header class="docs-header">
            <span class="docs-kicker">Architecture &amp; Quick Start</span>
            <h1>Learning OS V3.1 架构总览</h1>
            <p>
              Learning OS 是面向个人长期学习与 AI Agent 协作的知识任务操作系统。系统采用
              <strong>Spring Boot 3.4 模块化单体</strong> + <strong>PostgreSQL 16 (Flyway V001..V008)</strong> +
              <strong>Vue 3 / TanStack Query</strong> + <strong>Tauri v2 轻量桌面端</strong>。
            </p>
          </header>

          <section class="docs-section">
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
                <h3>全链路低延迟架构（V3.1）</h3>
                <p>
                  <code>GET /api/v1/bootstrap</code> 1-RTT 聚合返回会话、空间与首屏树/收件箱/视图/状态；后端热缓存 + 0ms
                  事件驱动驱逐 + HikariCP 跨境连接池保活；前端 SSE 实时失效 + 120s 长效内存缓存 + 路由分包空闲预取。
                </p>
              </div>
            </div>
          </section>

          <section class="docs-section">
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

          <section class="docs-section">
            <h2>3. 快速跳转</h2>
            <div class="docs-quick-links">
              <button type="button" class="docs-quick-card" @click="goSection('auth')">
                <KeyRound class="size-4 text-[var(--accent)]" />
                <div>
                  <strong>注册、登录与会话安全接口</strong>
                  <span>查看 /auth/register、/auth/login、/auth/refresh 完整示例</span>
                </div>
              </button>
              <button type="button" class="docs-quick-card" @click="goSection('mcp')">
                <Cpu class="size-4 text-[var(--accent)]" />
                <div>
                  <strong>MCP &amp; AI Agent 接入指南</strong>
                  <span>一键复制 Claude Code / Cursor / Codex 配置</span>
                </div>
              </button>
              <button type="button" class="docs-quick-card" @click="goSection('api')">
                <FileCode2 class="size-4 text-[var(--accent)]" />
                <div>
                  <strong>交互式 OpenAPI 接口字典</strong>
                  <span>按模块筛选全部 REST 接口并复制 curl</span>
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
              Learning OS V3 采用标准 <code>HS256</code> Access JWT（默认 15 分钟）+ 数据库可吊销 Refresh Session（默认 30
              天）双令牌体系，支持浏览器 Cookie、原生 Bearer JWT 与 AI Agent 令牌三通道严格隔离。
            </p>
          </header>

          <section class="docs-section">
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

          <section class="docs-section">
            <h2>认证与会话生命周期接口清单</h2>
            <div class="docs-endpoint-stack">
              <div v-for="ep in AUTH_ENDPOINT_DOCS" :key="`${ep.method}-${ep.path}`" class="docs-endpoint-card">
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
                  <CodeBlock :code="ep.buildCurl(currentOrigin)" language="bash" title="cURL 示例（自动适配当前域名）" />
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

          <section class="docs-section">
            <h2>1. 创建作用域令牌</h2>
            <ol class="docs-ol">
              <li>登录工作台后进入 <strong>设置 → AI 连接与 MCP</strong>（<code>/settings/ai-connections</code>）。</li>
              <li>勾选允许访问的 <code>workspaceIds</code> 与最小权限（<code>read</code>、<code>capture</code>、<code>write</code>、<code>organize</code>）。</li>
              <li>复制仅展示一次的 <code>los_mcp_*</code> 明文令牌（服务端数据库仅保存 SHA-256 摘要）。</li>
            </ol>
          </section>

          <section class="docs-section">
            <h2>2. 客户端一键配置模板</h2>
            <div class="grid gap-3">
              <CodeBlock :code="claudeCodeCmd" language="bash" title="Claude Code CLI" />
              <CodeBlock :code="cursorMcpJson" language="json" title="Cursor / Codex / T3 Code (mcp.json)" />
              <CodeBlock :code="mcpJsonRpcSample" language="bash" title="直接调用 JSON-RPC tools/call 示例" />
            </div>
          </section>

          <section class="docs-section">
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
                  <tr v-for="tool in MCP_TOOL_DOCS" :key="tool.name">
                    <td><code>{{ tool.name }}</code></td>
                    <td><code>{{ tool.permissions.join(' / ') }}</code></td>
                    <td><code>{{ tool.requiredParams }}</code></td>
                    <td>{{ tool.description }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>

          <section class="docs-section">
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
              实时读取当前后端契约 <code>/api/v1/openapi.json</code>，支持按模块筛选、关键字搜索、展开查看请求/响应 Schema 与一键复制 cURL。
            </p>
          </header>

          <OpenApiExplorer :origin="currentOrigin" :external-query="searchQuery" />
        </article>

        <!-- SECTION: SELF-HOSTING -->
        <article v-else class="docs-article">
          <header class="docs-header">
            <span class="docs-kicker">Local Development &amp; Self-Hosting</span>
            <h1>本地开发与私有化部署</h1>
            <p>
              以下示例均使用安全占位符，生产部署时请替换为高熵随机密钥与你的私有域名。
            </p>
          </header>

          <section class="docs-section">
            <h2>1. 本地开发与桌面端构建</h2>
            <CodeBlock :code="localDevCommands" language="bash" title="开发与构建命令" />
          </section>

          <section class="docs-section">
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

          <section class="docs-section">
            <h2>3. Flyway 数据库迁移约定</h2>
            <ul class="docs-ul">
              <li>历史迁移脚本 <code>V001..V008</code> 受 SHA-256 校验和保护，严禁原地修改。</li>
              <li>生产环境默认关闭应用启动自动迁移（<code>FLYWAY_ENABLED=false</code>），推荐通过 Session Pooler（5432）或直连执行受控迁移，运行时连接走 Transaction Pooler（6543, <code>prepareThreshold=0</code>）。</li>
            </ul>
          </section>
        </article>
      </main>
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
  width: min(1240px, calc(100% - 2rem));
  margin-inline: auto;
  min-height: 3.5rem;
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

.docs-search {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  flex: 0 1 320px;
  padding: 0 0.7rem;
  min-height: 2.1rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.docs-search-input {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--text-primary);
  font-size: 0.8rem;
  outline: none;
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

.docs-layout {
  width: min(1240px, calc(100% - 2rem));
  margin-inline: auto;
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  gap: 2rem;
  padding: 1.75rem 0 4rem;
}

.docs-sidebar {
  position: sticky;
  top: 4.75rem;
  align-self: start;
  display: grid;
  gap: 0.75rem;
}

.docs-nav-heading {
  padding-inline: 0.65rem;
  font-size: 0.72rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.docs-nav-list {
  display: grid;
  gap: 0.25rem;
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

.docs-sidebar-card {
  margin-top: 0.5rem;
  padding: 0.85rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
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
  font-size: clamp(1.55rem, 3vw, 2.1rem);
  font-weight: 700;
  letter-spacing: -0.03em;
}

.docs-header p {
  margin-top: 0.6rem;
  font-size: 0.92rem;
  line-height: 1.68;
  color: var(--text-secondary);
}

.docs-kicker {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 600;
  color: var(--accent);
}

.docs-section h2 {
  margin-bottom: 0.85rem;
  font-size: 1.12rem;
  font-weight: 650;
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
  line-height: 1.6;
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
  font-size: 0.8rem;
}

.docs-table th,
.docs-table td {
  padding: 0.6rem 0.75rem;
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

.docs-endpoint-stack {
  display: grid;
  gap: 1rem;
}

.docs-endpoint-card {
  padding: 1rem 1.1rem;
  border-radius: 12px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.docs-endpoint-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.55rem;
}

.docs-method {
  padding: 0.15rem 0.45rem;
  border-radius: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.72rem;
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
  padding: 0.12rem 0.5rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  font-size: 0.7rem;
  color: var(--text-muted);
}

@media (max-width: 860px) {
  .docs-layout {
    grid-template-columns: 1fr;
  }

  .docs-sidebar {
    position: static;
  }

  .docs-grid-2 {
    grid-template-columns: 1fr;
  }

  .docs-search {
    display: none;
  }
}
</style>
