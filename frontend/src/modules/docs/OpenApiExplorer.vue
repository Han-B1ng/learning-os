<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { Check, ChevronDown, ChevronRight, Copy, Download, RefreshCw, Search } from 'lucide-vue-next'
import {
  fetchPublicOpenApi,
  getCachedPublicOpenApi,
  type OpenApiDocument,
  type OpenApiOperation,
  type OpenApiSchema,
} from '@/api/openapi'
import CodeBlock from './CodeBlock.vue'

const props = withDefaults(
  defineProps<{
    origin: string
    externalQuery?: string
    selectedEndpointId?: string | null
  }>(),
  {
    externalQuery: '',
    selectedEndpointId: null,
  },
)

interface EndpointEntry {
  id: string
  domId: string
  method: string
  path: string
  tag: string
  summary: string
  description: string
  operation: OpenApiOperation
}

const HTTP_METHODS = ['get', 'post', 'put', 'patch', 'delete'] as const

const initialCached = getCachedPublicOpenApi()
const doc = ref<OpenApiDocument | null>(initialCached)
const loading = ref(!initialCached)
const error = ref('')
const activeTag = ref('ALL')
const localQuery = ref('')
const expandedIds = ref<Set<string>>(new Set())
const codeLangByEndpoint = ref<Record<string, 'curl' | 'fetch'>>({})
const copiedSpecUrl = ref(false)

const specUrl = computed(() => `${props.origin}/api/v1/openapi.json`)

function toDomId(id: string): string {
  return 'openapi-ep-' + id.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')
}

async function loadSpec(force = false) {
  if (!force && doc.value) {
    loading.value = false
    return
  }
  loading.value = true
  error.value = ''
  try {
    doc.value = await fetchPublicOpenApi({ force })
  } catch (err) {
    error.value = err instanceof Error ? err.message : '无法加载 OpenAPI 契约文档。'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadSpec(false)
})

const endpoints = computed<EndpointEntry[]>(() => {
  const paths = doc.value?.paths
  if (!paths) return []
  const list: EndpointEntry[] = []
  for (const [pathKey, methods] of Object.entries(paths)) {
    for (const method of HTTP_METHODS) {
      const op = methods?.[method]
      if (!op) continue
      const tag = op.tags?.[0] ?? inferTag(pathKey)
      const id = `${method.toUpperCase()} ${pathKey}`
      list.push({
        id,
        domId: toDomId(id),
        method: method.toUpperCase(),
        path: pathKey,
        tag,
        summary: op.summary ?? op.operationId ?? pathKey,
        description: op.description ?? '',
        operation: op,
      })
    }
  }
  return list
})

function inferTag(path: string): string {
  if (path.startsWith('/api/v1/auth')) return 'Auth'
  if (path.startsWith('/api/v1/admin')) return 'Admin'
  if (path.startsWith('/api/v1/bootstrap')) return 'Bootstrap'
  if (path.startsWith('/mcp') || path.startsWith('/api/v1/ai-connections')) return 'MCP & AI'
  return 'API'
}

const tags = computed(() => {
  const counts = new Map<string, number>()
  for (const ep of endpoints.value) {
    counts.set(ep.tag, (counts.get(ep.tag) ?? 0) + 1)
  }
  return Array.from(counts.entries())
    .sort((a, b) => a[0].localeCompare(b[0]))
    .map(([name, count]) => ({ name, count }))
})

const effectiveQuery = computed(() => (localQuery.value || props.externalQuery).trim().toLowerCase())

const filteredEndpoints = computed(() =>
  endpoints.value.filter((ep) => {
    if (activeTag.value !== 'ALL' && ep.tag !== activeTag.value) return false
    if (!effectiveQuery.value) return true
    const haystack = `${ep.method} ${ep.path} ${ep.tag} ${ep.summary} ${ep.description}`.toLowerCase()
    return haystack.includes(effectiveQuery.value)
  }),
)

function focusEndpoint(id: string | null | undefined) {
  if (!id) return
  activeTag.value = 'ALL'
  localQuery.value = ''
  const next = new Set(expandedIds.value)
  next.add(id)
  expandedIds.value = next
  void nextTick(() => {
    const el = document.getElementById(toDomId(id))
    if (typeof el?.scrollIntoView === 'function') {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }
  })
}

watch(
  () => [props.selectedEndpointId, endpoints.value.length] as const,
  ([selectedId, count]) => {
    if (selectedId && count > 0) {
      focusEndpoint(selectedId)
    }
  },
  { immediate: true },
)

function toggleExpand(id: string) {
  const next = new Set(expandedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedIds.value = next
}

function getCodeLang(id: string): 'curl' | 'fetch' {
  return codeLangByEndpoint.value[id] ?? 'curl'
}

function setCodeLang(id: string, lang: 'curl' | 'fetch') {
  codeLangByEndpoint.value = { ...codeLangByEndpoint.value, [id]: lang }
}

function resolveSchema(schema?: OpenApiSchema): { name?: string; resolved?: OpenApiSchema; isArray?: boolean } {
  if (!schema) return {}
  if (schema.$ref) {
    const name = schema.$ref.replace(/^#\/components\/schemas\//, '')
    const resolved = doc.value?.components?.schemas?.[name]
    return { name, resolved, isArray: false }
  }
  if (schema.type === 'array' && schema.items?.$ref) {
    const refName = schema.items.$ref.replace(/^#\/components\/schemas\//, '')
    const resolved = doc.value?.components?.schemas?.[refName]
    return { name: `${refName}[]`, resolved, isArray: true }
  }
  return { resolved: schema, isArray: schema.type === 'array' }
}

function formatSchemaType(schema?: OpenApiSchema): string {
  if (!schema) return 'any'
  if (schema.$ref) return schema.$ref.replace(/^#\/components\/schemas\//, '')
  if (schema.type === 'array') return `${formatSchemaType(schema.items)}[]`
  if (schema.format) return `${schema.type ?? 'string'} (${schema.format})`
  if (schema.enum?.length) return schema.enum.join(' | ')
  return schema.type ?? 'object'
}

function buildSampleValue(schema?: OpenApiSchema, depth = 0, seen = new Set<string>()): unknown {
  if (!schema || depth > 3) return null
  if (schema.$ref) {
    const refName = schema.$ref.replace(/^#\/components\/schemas\//, '')
    if (seen.has(refName)) return `<${refName}>`
    const target = doc.value?.components?.schemas?.[refName]
    if (!target) return {}
    const nextSeen = new Set(seen)
    nextSeen.add(refName)
    return buildSampleValue(target, depth + 1, nextSeen)
  }
  if (schema.enum?.length) return schema.enum[0]
  if (schema.type === 'boolean') return false
  if (schema.type === 'integer') return 1
  if (schema.type === 'number') return 1.0
  if (schema.type === 'array') {
    return schema.items ? [buildSampleValue(schema.items, depth + 1, seen)] : []
  }
  if (schema.properties) {
    const obj: Record<string, unknown> = {}
    for (const [key, prop] of Object.entries(schema.properties).slice(0, 8)) {
      obj[key] = buildSampleValue(prop, depth + 1, seen)
    }
    return obj
  }
  if (schema.type === 'object') return {}
  if (schema.format === 'uuid') return '01950000-0000-7000-8000-000000000000'
  if (schema.format === 'date-time') return '2026-12-15T08:00:00Z'
  if (schema.format === 'date') return '2026-12-15'
  if (schema.format === 'email') return 'learner@example.com'
  return 'string'
}

function extractBodySchema(op: OpenApiOperation) {
  const content = op.requestBody?.content
  const json = content?.['application/json'] ?? Object.values(content ?? {})[0]
  return {
    raw: json?.schema,
    ...resolveSchema(json?.schema),
  }
}

function buildRequestExampleJson(op: OpenApiOperation): string | null {
  const body = extractBodySchema(op)
  if (!body.raw) return null
  const sample = buildSampleValue(body.raw)
  return JSON.stringify(sample, null, 2)
}

function extractResponseSchemas(op: OpenApiOperation) {
  const responses = op.responses ?? {}
  return Object.entries(responses).map(([status, def]) => {
    const content = def.content
    const media = content?.['application/json'] ?? content?.['*/*'] ?? Object.values(content ?? {})[0]
    const schemaInfo = resolveSchema(media?.schema)
    return {
      status,
      description: def.description ?? '',
      schemaName: schemaInfo.name,
      schema: schemaInfo.resolved,
      rawSchema: media?.schema,
    }
  })
}

function buildPrimaryResponseExampleJson(op: OpenApiOperation): string | null {
  const responses = extractResponseSchemas(op)
  const preferred =
    responses.find((r) => r.status.startsWith('2') && r.rawSchema) ??
    responses.find((r) => Boolean(r.rawSchema))
  if (!preferred?.rawSchema) return null
  return JSON.stringify(buildSampleValue(preferred.rawSchema), null, 2)
}

function isPublicEndpoint(path: string): boolean {
  return (
    path === '/api/v1/health' ||
    path === '/api/v1/openapi.json' ||
    path === '/api/v1/mcp/skill.md' ||
    path === '/api/v1/bootstrap' ||
    path === '/api/v1/auth/login' ||
    path === '/api/v1/auth/register'
  )
}

function buildCurlForEndpoint(ep: EndpointEntry): string {
  const samplePath = ep.path.replace(/\{([^}]+)\}/g, '<$1>')
  const lines = [`curl -X ${ep.method} "${props.origin}${samplePath}"`]

  if (ep.path === '/mcp') {
    lines.push('  -H "Authorization: Bearer los_mcp_your_token_here"')
  } else if (!isPublicEndpoint(ep.path)) {
    lines.push('  -H "Authorization: Bearer <accessToken>"')
  }

  if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(ep.method) && ep.path !== '/mcp') {
    lines.push(`  -H "Origin: ${props.origin}"`)
  }

  const reqJson = buildRequestExampleJson(ep.operation)
  if (reqJson) {
    lines.push('  -H "Content-Type: application/json"')
    lines.push(`  -d '${reqJson}'`)
  }

  return lines.join(' \\\n')
}

function buildFetchForEndpoint(ep: EndpointEntry): string {
  const samplePath = ep.path.replace(/\{([^}]+)\}/g, '<$1>')
  const reqJson = buildRequestExampleJson(ep.operation)
  const headers: Record<string, string> = {}
  if (ep.path === '/mcp') {
    headers.Authorization = 'Bearer los_mcp_your_token_here'
  } else if (!isPublicEndpoint(ep.path)) {
    headers.Authorization = 'Bearer <accessToken>'
  }
  if (reqJson) {
    headers['Content-Type'] = 'application/json'
  }

  const lines = [`const res = await fetch("${props.origin}${samplePath}", {`]
  lines.push(`  method: "${ep.method}",`)
  lines.push('  credentials: "include",')
  if (Object.keys(headers).length > 0) {
    lines.push(`  headers: ${JSON.stringify(headers, null, 4).replace(/\n/g, '\n  ')},`)
  }
  if (reqJson) {
    lines.push(`  body: JSON.stringify(${reqJson.replace(/\n/g, '\n  ')}),`)
  }
  lines.push('});')
  lines.push('if (!res.ok) throw new Error(`HTTP ${res.status}`);')
  if (ep.method !== 'DELETE') {
    const markdown = ep.operation.responses?.['200']?.content?.['text/markdown']
    lines.push(markdown ? 'const data = await res.text();' : 'const data = await res.json();')
    lines.push('console.log(data);')
  }
  return lines.join('\n')
}

async function copySpecUrl() {
  try {
    await navigator.clipboard.writeText(specUrl.value)
    copiedSpecUrl.value = true
    window.setTimeout(() => {
      copiedSpecUrl.value = false
    }, 1800)
  } catch {
    // Clipboard unavailable
  }
}
</script>

<template>
  <div id="api-explorer" class="oa-root">
    <div class="oa-toolbar">
      <div class="oa-search-wrap">
        <Search class="size-4 text-[var(--text-muted)]" aria-hidden="true" />
        <input
          v-model="localQuery"
          type="search"
          class="oa-search-input"
          placeholder="搜索路径、摘要或模块（如 /auth/login、bootstrap、tasks）…"
          aria-label="搜索 OpenAPI 接口"
        />
      </div>

      <div class="oa-toolbar-actions">
        <button type="button" class="oa-btn" @click="copySpecUrl">
          <Check v-if="copiedSpecUrl" class="size-3.5" />
          <Copy v-else class="size-3.5" />
          {{ copiedSpecUrl ? '已复制 Spec URL' : '复制 OpenAPI URL' }}
        </button>
        <a :href="specUrl" download="learning-os-openapi.json" class="oa-btn">
          <Download class="size-3.5" /> 下载 JSON
        </a>
      </div>
    </div>

    <div class="oa-spec-hint">
      <span>可直接将 <code>{{ specUrl }}</code> 导入 Apifox / Postman / Bruno。</span>
      <span v-if="doc" class="font-mono text-xs text-[var(--text-muted)]">
        OpenAPI {{ doc.openapi }} · v{{ doc.info.version }} · 共 {{ endpoints.length }} 个端点
      </span>
    </div>

    <div v-if="loading" class="oa-state" role="status">正在加载实时 OpenAPI 3 契约…</div>
    <div v-else-if="error" class="oa-state oa-state-error" role="alert">
      <p>{{ error }}</p>
      <button type="button" class="oa-btn" @click="loadSpec(true)">
        <RefreshCw class="size-3.5" /> 重试加载
      </button>
    </div>

    <template v-else>
      <div class="oa-tags" role="tablist" aria-label="按模块筛选接口">
        <button
          type="button"
          class="oa-tag"
          :class="{ 'is-active': activeTag === 'ALL' }"
          @click="activeTag = 'ALL'"
        >
          全部 ({{ endpoints.length }})
        </button>
        <button
          v-for="tag in tags"
          :key="tag.name"
          type="button"
          class="oa-tag"
          :class="{ 'is-active': activeTag === tag.name }"
          @click="activeTag = tag.name"
        >
          {{ tag.name }} ({{ tag.count }})
        </button>
      </div>

      <p v-if="filteredEndpoints.length === 0" class="oa-state">未找到匹配的接口，请调整关键字或模块筛选。</p>

      <div v-else class="oa-list">
        <article
          v-for="ep in filteredEndpoints"
          :id="ep.domId"
          :key="ep.id"
          class="oa-card"
          :class="{ 'is-highlighted': selectedEndpointId === ep.id }"
        >
          <button
            type="button"
            class="oa-card-head"
            :aria-expanded="expandedIds.has(ep.id)"
            @click="toggleExpand(ep.id)"
          >
            <ChevronDown v-if="expandedIds.has(ep.id)" class="size-4 shrink-0 text-[var(--text-muted)]" />
            <ChevronRight v-else class="size-4 shrink-0 text-[var(--text-muted)]" />
            <span class="oa-method" :class="`oa-method--${ep.method.toLowerCase()}`">{{ ep.method }}</span>
            <code class="oa-path">{{ ep.path }}</code>
            <span class="oa-summary">{{ ep.summary }}</span>
            <span class="oa-tag-pill">{{ ep.tag }}</span>
          </button>

          <div v-if="expandedIds.has(ep.id)" class="oa-card-body">
            <p v-if="ep.description" class="text-sm text-[var(--text-secondary)]">{{ ep.description }}</p>

            <div v-if="ep.operation.parameters?.length" class="oa-block">
              <h4>参数（Query / Path）</h4>
              <div class="oa-table-wrap">
                <table class="oa-table">
                  <thead>
                    <tr>
                      <th>名称</th>
                      <th>位置</th>
                      <th>类型</th>
                      <th>必填</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="param in ep.operation.parameters" :key="`${param.in}-${param.name}`">
                      <td><code>{{ param.name }}</code></td>
                      <td>{{ param.in }}</td>
                      <td><code>{{ formatSchemaType(param.schema) }}</code></td>
                      <td>{{ param.required ? '是' : '否' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>

            <div v-if="extractBodySchema(ep.operation).resolved" class="oa-block">
              <h4>
                请求体 Schema
                <code v-if="extractBodySchema(ep.operation).name" class="ml-1.5">{{ extractBodySchema(ep.operation).name }}</code>
              </h4>
              <div v-if="extractBodySchema(ep.operation).resolved?.properties" class="oa-table-wrap">
                <table class="oa-table">
                  <thead>
                    <tr>
                      <th>字段</th>
                      <th>类型</th>
                      <th>说明</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr
                      v-for="(prop, key) in extractBodySchema(ep.operation).resolved?.properties"
                      :key="key"
                    >
                      <td>
                        <code>{{ key }}</code>
                        <span
                          v-if="extractBodySchema(ep.operation).resolved?.required?.includes(String(key))"
                          class="oa-req"
                        >*</span>
                      </td>
                      <td><code>{{ formatSchemaType(prop) }}</code></td>
                      <td>{{ prop.description || '—' }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-if="buildRequestExampleJson(ep.operation)" class="mt-2.5">
                <CodeBlock
                  :code="buildRequestExampleJson(ep.operation)!"
                  language="json"
                  title="Request JSON 示例"
                />
              </div>
            </div>

            <div class="oa-block">
              <h4>响应结构</h4>
              <div class="oa-responses">
                <div v-for="res in extractResponseSchemas(ep.operation)" :key="res.status" class="oa-res-row">
                  <span class="oa-status">{{ res.status }}</span>
                  <span class="text-xs text-[var(--text-secondary)]">{{ res.description || 'OK' }}</span>
                  <code v-if="res.schemaName" class="ml-auto text-xs">{{ res.schemaName }}</code>
                </div>
              </div>
              <div v-if="buildPrimaryResponseExampleJson(ep.operation)" class="mt-2.5">
                <CodeBlock
                  :code="buildPrimaryResponseExampleJson(ep.operation)!"
                  language="json"
                  title="Response JSON 负载结构"
                />
              </div>
            </div>

            <div class="oa-block">
              <div class="oa-lang-head">
                <h4>请求代码示例</h4>
                <div class="oa-lang-tabs" role="tablist" aria-label="代码示例语言切换">
                  <button
                    type="button"
                    role="tab"
                    class="oa-lang-tab"
                    :class="{ 'is-active': getCodeLang(ep.id) === 'curl' }"
                    :aria-selected="getCodeLang(ep.id) === 'curl'"
                    @click="setCodeLang(ep.id, 'curl')"
                  >
                    cURL
                  </button>
                  <button
                    type="button"
                    role="tab"
                    class="oa-lang-tab"
                    :class="{ 'is-active': getCodeLang(ep.id) === 'fetch' }"
                    :aria-selected="getCodeLang(ep.id) === 'fetch'"
                    @click="setCodeLang(ep.id, 'fetch')"
                  >
                    TypeScript (fetch)
                  </button>
                </div>
              </div>
              <CodeBlock
                v-if="getCodeLang(ep.id) === 'curl'"
                :code="buildCurlForEndpoint(ep)"
                language="bash"
                :title="`cURL · ${ep.method} ${ep.path}`"
              />
              <CodeBlock
                v-else
                :code="buildFetchForEndpoint(ep)"
                language="typescript"
                :title="`TypeScript (fetch) · ${ep.method} ${ep.path}`"
              />
            </div>
          </div>
        </article>
      </div>
    </template>
  </div>
</template>

<style scoped>
.oa-root {
  display: grid;
  gap: 0.9rem;
}

.oa-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.65rem;
}

.oa-search-wrap {
  display: flex;
  align-items: center;
  gap: 0.5rem;
  flex: 1 1 260px;
  padding: 0 0.75rem;
  min-height: 2.35rem;
  border-radius: 9px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.oa-search-input {
  width: 100%;
  border: 0;
  background: transparent;
  color: var(--text-primary);
  font-size: 0.84rem;
  outline: none;
}

.oa-toolbar-actions {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.oa-btn {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.45rem 0.75rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-primary);
  font-size: 0.78rem;
  text-decoration: none;
  cursor: pointer;
}

.oa-btn:hover {
  border-color: var(--border-strong);
  background: var(--bg-surface-hover);
}

.oa-spec-hint {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  padding: 0.6rem 0.85rem;
  border-radius: 9px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
  font-size: 0.78rem;
  color: var(--text-secondary);
}

.oa-spec-hint code {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  color: var(--accent);
}

.oa-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 0.4rem;
}

.oa-tag {
  padding: 0.28rem 0.62rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 0.75rem;
  cursor: pointer;
}

.oa-tag.is-active {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 560;
}

.oa-list {
  display: grid;
  gap: 0.5rem;
}

.oa-card {
  border: 1px solid var(--border-subtle);
  border-radius: 10px;
  background: var(--bg-surface);
  overflow: hidden;
  scroll-margin-top: 4.5rem;
}

.oa-card.is-highlighted {
  border-color: var(--accent);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--accent) 22%, transparent);
}

.oa-card-head {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.68rem 0.85rem;
  border: 0;
  background: transparent;
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
}

.oa-card-head:hover {
  background: var(--bg-surface-hover);
}

.oa-method {
  min-width: 3.6rem;
  text-align: center;
  padding: 0.14rem 0.42rem;
  border-radius: 6px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.7rem;
  font-weight: 700;
}

.oa-method--get { background: color-mix(in srgb, var(--status-blue) 16%, transparent); color: var(--status-blue); }
.oa-method--post { background: color-mix(in srgb, var(--status-green) 16%, transparent); color: var(--status-green); }
.oa-method--patch,
.oa-method--put { background: color-mix(in srgb, var(--status-yellow) 16%, transparent); color: var(--status-yellow); }
.oa-method--delete { background: color-mix(in srgb, #ef4444 16%, transparent); color: #ef4444; }

.oa-path {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.8rem;
  color: var(--text-primary);
}

.oa-summary {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 0.78rem;
  color: var(--text-muted);
}

.oa-tag-pill {
  padding: 0.12rem 0.45rem;
  border-radius: 5px;
  background: var(--bg-surface-subtle);
  font-size: 0.7rem;
  color: var(--text-muted);
  flex-shrink: 0;
}

.oa-card-body {
  display: grid;
  gap: 0.95rem;
  padding: 0.95rem 1rem 1.05rem;
  border-top: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.oa-block h4 {
  margin-bottom: 0.45rem;
  font-size: 0.78rem;
  font-weight: 620;
  color: var(--text-secondary);
}

.oa-lang-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.5rem;
  margin-bottom: 0.45rem;
}

.oa-lang-head h4 {
  margin-bottom: 0;
}

.oa-lang-tabs {
  display: inline-flex;
  padding: 0.16rem;
  border-radius: 7px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.oa-lang-tab {
  padding: 0.22rem 0.55rem;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-muted);
  font-size: 0.72rem;
  font-weight: 560;
  cursor: pointer;
}

.oa-lang-tab.is-active {
  background: var(--accent-soft);
  color: var(--accent);
}

.oa-table-wrap {
  overflow-x: auto;
  border: 1px solid var(--border-subtle);
  border-radius: 8px;
  background: var(--bg-surface);
}

.oa-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.78rem;
}

.oa-table th,
.oa-table td {
  padding: 0.48rem 0.65rem;
  border-bottom: 1px solid var(--border-subtle);
  text-align: left;
}

.oa-table tr:last-child td {
  border-bottom: 0;
}

.oa-table th {
  font-weight: 600;
  color: var(--text-muted);
  background: var(--bg-surface-subtle);
}

.oa-req {
  margin-left: 0.2rem;
  color: #ef4444;
}

.oa-responses {
  display: grid;
  gap: 0.35rem;
}

.oa-res-row {
  display: flex;
  align-items: center;
  gap: 0.55rem;
  padding: 0.4rem 0.65rem;
  border-radius: 7px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
}

.oa-status {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.74rem;
  font-weight: 650;
  color: var(--status-green);
}

.oa-state {
  padding: 1.5rem;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.85rem;
  color: var(--text-secondary);
  text-align: center;
}

.oa-state-error {
  display: grid;
  justify-items: center;
  gap: 0.65rem;
}
</style>
