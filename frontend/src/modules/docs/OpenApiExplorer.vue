<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Check, ChevronDown, ChevronRight, Copy, Download, RefreshCw, Search } from 'lucide-vue-next'
import { fetchPublicOpenApi, type OpenApiDocument, type OpenApiOperation, type OpenApiSchema } from '@/api/openapi'
import CodeBlock from './CodeBlock.vue'

const props = withDefaults(
  defineProps<{
    origin: string
    externalQuery?: string
  }>(),
  {
    externalQuery: '',
  },
)

interface EndpointEntry {
  id: string
  method: string
  path: string
  tag: string
  summary: string
  description: string
  operation: OpenApiOperation
}

const HTTP_METHODS = ['get', 'post', 'put', 'patch', 'delete'] as const

const doc = ref<OpenApiDocument | null>(null)
const loading = ref(true)
const error = ref('')
const activeTag = ref('ALL')
const localQuery = ref('')
const expandedIds = ref<Set<string>>(new Set())
const copiedSpecUrl = ref(false)

const specUrl = computed(() => `${props.origin}/api/v1/openapi.json`)

async function loadSpec() {
  loading.value = true
  error.value = ''
  try {
    doc.value = await fetchPublicOpenApi()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '无法加载 OpenAPI 契约文档。'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadSpec()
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
      list.push({
        id: `${method.toUpperCase()} ${pathKey}`,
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

function toggleExpand(id: string) {
  const next = new Set(expandedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expandedIds.value = next
}

function resolveSchema(schema?: OpenApiSchema): { name?: string; resolved?: OpenApiSchema } {
  if (!schema) return {}
  if (schema.$ref) {
    const name = schema.$ref.replace(/^#\/components\/schemas\//, '')
    const resolved = doc.value?.components?.schemas?.[name]
    return { name, resolved }
  }
  if (schema.type === 'array' && schema.items?.$ref) {
    const name = `${schema.items.$ref.replace(/^#\/components\/schemas\//, '')}[]`
    const resolved = doc.value?.components?.schemas?.[schema.items.$ref.replace(/^#\/components\/schemas\//, '')]
    return { name, resolved }
  }
  return { resolved: schema }
}

function formatSchemaType(schema?: OpenApiSchema): string {
  if (!schema) return 'any'
  if (schema.$ref) return schema.$ref.replace(/^#\/components\/schemas\//, '')
  if (schema.type === 'array') return `${formatSchemaType(schema.items)}[]`
  if (schema.format) return `${schema.type ?? 'string'} (${schema.format})`
  if (schema.enum?.length) return schema.enum.join(' | ')
  return schema.type ?? 'object'
}

function extractBodySchema(op: OpenApiOperation) {
  const content = op.requestBody?.content
  const json = content?.['application/json'] ?? Object.values(content ?? {})[0]
  return resolveSchema(json?.schema)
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
    }
  })
}

function buildCurlForEndpoint(ep: EndpointEntry): string {
  const samplePath = ep.path.replace(/\{([^}]+)\}/g, '<$1>')
  const lines = [`curl -X ${ep.method} "${props.origin}${samplePath}"`]
  const isPublic =
    ep.path === '/api/v1/health' ||
    ep.path === '/api/v1/openapi.json' ||
    ep.path === '/api/v1/bootstrap' ||
    ep.path === '/api/v1/auth/login' ||
    ep.path === '/api/v1/auth/register'

  if (ep.path === '/mcp') {
    lines.push('  -H "Authorization: Bearer los_mcp_your_token_here"')
  } else if (!isPublic) {
    lines.push('  -H "Authorization: Bearer <accessToken>"')
  }

  if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(ep.method) && ep.path !== '/mcp') {
    lines.push(`  -H "Origin: ${props.origin}"`)
  }

  const body = extractBodySchema(ep.operation)
  if (body.resolved?.properties) {
    lines.push('  -H "Content-Type: application/json"')
    const sampleObj: Record<string, unknown> = {}
    for (const [key, prop] of Object.entries(body.resolved.properties).slice(0, 6)) {
      if (prop.type === 'boolean') sampleObj[key] = false
      else if (prop.type === 'integer' || prop.type === 'number') sampleObj[key] = 1
      else if (prop.type === 'array') sampleObj[key] = []
      else sampleObj[key] = prop.format === 'uuid' ? '01950000-0000-7000-8000-000000000000' : `<${key}>`
    }
    lines.push(`  -d '${JSON.stringify(sampleObj, null, 2)}'`)
  }

  return lines.join(' \\\n')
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
  <div class="oa-root">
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
      <button type="button" class="oa-btn" @click="loadSpec">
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
        <article v-for="ep in filteredEndpoints" :key="ep.id" class="oa-card">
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
            </div>

            <div class="oa-block">
              <h4>cURL 示例</h4>
              <CodeBlock :code="buildCurlForEndpoint(ep)" language="bash" :title="`${ep.method} ${ep.path}`" />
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
  gap: 0.9rem;
  padding: 0.9rem 1rem 1rem;
  border-top: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}

.oa-block h4 {
  margin-bottom: 0.45rem;
  font-size: 0.78rem;
  font-weight: 620;
  color: var(--text-secondary);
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
