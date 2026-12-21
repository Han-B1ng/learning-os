<script setup lang="ts">
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { computed, ref } from 'vue'
import { Check, Copy, KeyRound, Plus, ShieldAlert, ShieldOff, Zap } from 'lucide-vue-next'
import { getMcpEndpoint } from '@/api/aiConnections'
import { MCP_SKILL_CLIENTS, skillInstallCommand } from '@/api/mcpSkill'
import { normalizeApiError } from '@/api/client'
import {
  useAiConnectionsQuery,
  useCreateAiConnectionMutation,
  useRevokeAiConnectionMutation,
  useWorkspacesQuery,
} from '@/api/queries'
import type { AiConnectionResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'

defineProps<{ embedded?: boolean }>()
const store = useWorkbenchStore()
const mcpAddress = getMcpEndpoint()
const codexCommand = `codex mcp add learning-os --url ${mcpAddress} --bearer-token-env-var LEARNING_OS_MCP_TOKEN`

async function copyCodexCommand() {
  try {
    await navigator.clipboard.writeText(codexCommand)
    store.pushToast('已复制 Codex CLI 命令', 'success')
  } catch {
    store.pushToast('无法访问剪贴板', 'error')
  }
}

const skillClient = ref('codex')
const currentSkillCommand = computed(() => {
  const client = MCP_SKILL_CLIENTS.find(({ value }) => value === skillClient.value) ?? MCP_SKILL_CLIENTS[0]
  return skillInstallCommand(window.location.origin, client)
})

async function copySkillInstallCommand() {
  try {
    await navigator.clipboard.writeText(currentSkillCommand.value)
    store.pushToast('已复制官方 Skill 安装命令', 'success')
  } catch {
    store.pushToast('无法访问剪贴板', 'error')
  }
}

const connectionsQuery = useAiConnectionsQuery()
const workspacesQuery = useWorkspacesQuery()
const createMutation = useCreateAiConnectionMutation()
const revokeMutation = useRevokeAiConnectionMutation()

const connections = computed(() => connectionsQuery.data.value ?? [])
const workspaces = computed(() => workspacesQuery.data.value ?? [])
const workspaceNameMap = computed(() => new Map(workspaces.value.map((w) => [w.id, w.name])))

const ALL_PERMISSIONS = [
  { key: 'read', label: 'read', desc: '读取知识树、图谱与任务状态' },
  { key: 'capture', label: 'capture', desc: '向收件箱快速捕获学习想法' },
  { key: 'write', label: 'write', desc: '创建与更新任务、笔记和学习资料' },
  { key: 'organize', label: 'organize', desc: '整理任务归属板块与板块结构' },
] as const

const PROVIDER_OPTIONS = [
  { value: 'claude', label: 'Claude Desktop / MCP' },
  { value: 'cursor', label: 'Cursor' },
  { value: 'codex', label: 'Codex CLI' },
  { value: 'custom', label: '自定义 MCP 客户端' },
]

// Create modal state
const createOpen = ref(false)
const nameDraft = ref('')
const providerDraft = ref('claude')
const selectedWorkspaceIds = ref<UUID[]>([])
const selectedPermissions = ref<string[]>(['read', 'capture'])
const createError = ref('')

// One-time token modal state (cleared immediately on close)
const revealedToken = ref('')
const revealedConnectionName = ref('')
const copied = ref(false)

// Revoke modal state
const revokeTarget = ref<AiConnectionResponse | null>(null)
const revokeError = ref('')

const dateTimeFormat = new Intl.DateTimeFormat('zh-CN', {
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function formatTimestamp(iso: string | null): string {
  if (!iso) return '尚未使用'
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? '—' : dateTimeFormat.format(date)
}

function openCreateModal() {
  nameDraft.value = ''
  providerDraft.value = 'claude'
  selectedWorkspaceIds.value = store.activeWorkspaceId ? [store.activeWorkspaceId] : workspaces.value.slice(0, 1).map((w) => w.id)
  selectedPermissions.value = ['read', 'capture']
  createError.value = ''
  createOpen.value = true
}

function toggleWorkspace(id: UUID) {
  if (selectedWorkspaceIds.value.includes(id)) {
    selectedWorkspaceIds.value = selectedWorkspaceIds.value.filter((item) => item !== id)
  } else {
    selectedWorkspaceIds.value = [...selectedWorkspaceIds.value, id]
  }
}

function togglePermission(perm: string) {
  if (selectedPermissions.value.includes(perm)) {
    selectedPermissions.value = selectedPermissions.value.filter((item) => item !== perm)
  } else {
    selectedPermissions.value = [...selectedPermissions.value, perm]
  }
}

async function submitCreate() {
  const name = nameDraft.value.trim()
  if (!name) return
  if (!selectedWorkspaceIds.value.length) {
    createError.value = '请至少选择一个授权工作空间。'
    return
  }
  if (!selectedPermissions.value.length) {
    createError.value = '请至少勾选一项最小权限。'
    return
  }
  createError.value = ''
  try {
    const res = await createMutation.mutateAsync({
      name,
      provider: providerDraft.value,
      workspaceIds: selectedWorkspaceIds.value,
      permissions: selectedPermissions.value,
    })
    createOpen.value = false
    revealedConnectionName.value = res.connection.name
    revealedToken.value = res.plainTextToken
    copied.value = false
    store.pushToast(`已创建 AI 连接「${res.connection.name}」`, 'success')
  } catch (err) {
    createError.value = normalizeApiError(err).message
  }
}

async function copyToken() {
  if (!revealedToken.value) return
  try {
    await navigator.clipboard.writeText(revealedToken.value)
    copied.value = true
    store.pushToast('已复制 MCP Token 到剪贴板', 'success')
  } catch {
    store.pushToast('复制失败，请手动选中复制', 'error')
  }
}

function closeTokenModal() {
  revealedToken.value = ''
  revealedConnectionName.value = ''
  copied.value = false
}

async function confirmRevoke() {
  const target = revokeTarget.value
  if (!target || revokeMutation.isPending.value) return
  revokeError.value = ''
  try {
    await revokeMutation.mutateAsync(target.id)
    store.pushToast(`已撤销「${target.name}」访问权限`, 'success')
    revokeTarget.value = null
  } catch (err) {
    revokeError.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <section :class="embedded ? 'los-ai-settings' : 'node-workspace-main h-full'">
    <div class="los-setting-card">
      <h2>MCP 接入</h2>
      <div class="los-setting-row"><span>服务地址</span><code class="break-all">{{ mcpAddress }}</code></div>
      <div class="los-field">
        <span>Codex CLI</span>
        <code class="los-command-code">{{ codexCommand }}</code>
      </div>
      <div class="flex flex-wrap items-center justify-between gap-2">
        <p class="los-muted">将连接令牌设置为环境变量 <code>LEARNING_OS_MCP_TOKEN</code>。</p>
        <button type="button" class="wb-button wb-outlined" @click="copyCodexCommand"><Copy class="size-3.5" /> 复制命令</button>
      </div>
    </div>
    <div class="los-setting-card">
      <h2>官方 Learning OS Skill（SKILL.md）</h2>
      <p>为客户端注入先搜后写、增量追加、图谱关联与费曼复述规范，自动匹配工作区语言并节省上下文 Token。</p>
      <div class="flex flex-wrap items-center gap-2">
        <ChoiceMenu v-model="skillClient" label="Skill 客户端" :options="MCP_SKILL_CLIENTS" />
        <code class="los-endpoint flex-1 min-w-[240px]">{{ currentSkillCommand }}</code>
        <button type="button" class="wb-button wb-outlined" @click="copySkillInstallCommand">
          <Copy class="size-3.5" /> 复制 Skill 安装命令
        </button>
      </div>
    </div>
    <div :class="embedded ? 'los-ai-toolbar' : 'view-toolbar'">
      <div class="flex items-center gap-2">
        <Zap class="size-4 text-[var(--text-secondary)]" />
        <h2 class="text-sm font-semibold text-[var(--text-primary)]">MCP 连接</h2>
        <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ connections.length }}</span>
      </div>

      <button type="button" class="wb-button wb-primary ml-auto" @click="openCreateModal">
        <Plus class="size-3.5" /> 新建连接
      </button>
    </div>

    <div :class="embedded ? 'min-w-0' : 'min-h-0 flex-1 overflow-auto p-6'">
      <p v-if="connectionsQuery.isLoading.value" role="status" class="text-xs text-[var(--text-muted)]">
        正在加载 AI 连接…
      </p>
      <div v-else-if="connectionsQuery.isError.value" role="alert" class="flex items-center gap-2">
        <span class="wb-error text-xs">{{ normalizeApiError(connectionsQuery.error.value).message }}</span>
        <button type="button" class="wb-button" @click="connectionsQuery.refetch()">重试</button>
      </div>
      <div v-else-if="!connections.length" class="py-12 text-center">
        <p class="text-sm text-[var(--text-secondary)]">尚未创建独立的 MCP 连接</p>
        <button type="button" class="wb-button wb-primary mx-auto mt-3" @click="openCreateModal">
          <Plus class="size-3.5" /> 创建首个 MCP 连接
        </button>
      </div>
      <ul v-else class="grid gap-2.5 max-w-4xl">
        <li
          v-for="conn in connections"
          :key="conn.id"
          class="ai-conn-row"
          :class="{ 'is-revoked': Boolean(conn.revokedAt) }"
        >
          <div class="min-w-0 flex-1">
            <div class="flex flex-wrap items-center gap-2">
              <span
                class="status-dot"
                :style="{ backgroundColor: conn.revokedAt ? 'var(--status-gray)' : 'var(--status-green)' }"
              />
              <span class="font-medium text-[var(--text-primary)]">{{ conn.name }}</span>
              <span class="wb-badge text-[11px]! py-0.5!">{{ conn.provider }}</span>
              <span class="font-mono text-xs tabular-nums text-[var(--text-muted)]">{{ conn.tokenPrefix }}…</span>
              <span v-if="conn.revokedAt" class="wb-badge text-[11px]! py-0.5! text-[var(--text-muted)]!">已撤销</span>
              <span v-else class="wb-badge text-[11px]! py-0.5! text-[var(--status-green)]!">活跃</span>
            </div>

            <div class="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-[var(--text-muted)]">
              <span>
                空间：
                <span class="text-[var(--text-secondary)]">
                  {{ conn.workspaceIds.map((id) => workspaceNameMap.get(id) ?? id.slice(0, 8)).join('、') || '无' }}
                </span>
              </span>
              <span class="tabular-nums">最后使用：{{ formatTimestamp(conn.lastUsedAt) }}</span>
            </div>

            <div class="mt-2 flex flex-wrap items-center gap-1.5">
              <span
                v-for="perm in conn.permissions"
                :key="perm"
                class="rounded border border-[var(--border-subtle)] bg-[var(--bg-app)] px-1.5 py-0.5 font-mono text-[11px] text-[var(--text-secondary)]"
              >
                {{ perm }}
              </span>
            </div>
          </div>

          <div class="shrink-0">
            <button
              v-if="!conn.revokedAt"
              type="button"
              class="wb-button wb-error"
              @click="revokeTarget = conn; revokeError = ''"
            >
              <ShieldOff class="size-3.5" /> 撤销
            </button>
          </div>
        </li>
      </ul>
    </div>

    <!-- Create MCP Connection Modal -->
    <BaseModal :open="createOpen" :busy="createMutation.isPending.value" title="新建 MCP 连接" @close="createOpen = false">
      <form class="grid gap-3.5" @submit.prevent="submitCreate">
        <label class="grid gap-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">连接名称</span>
          <input
            v-model="nameDraft"
            class="wb-field"
            maxlength="100"
            required
            autofocus
            placeholder="例如：日常学习助手 / Cursor MCP"
            aria-label="连接名称"
          />
        </label>

        <div class="grid gap-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">客户端 Provider</span>
          <ChoiceMenu v-model="providerDraft" label="客户端 Provider" :options="PROVIDER_OPTIONS"  />
        </div>

        <fieldset class="grid gap-1.5 text-xs">
          <legend class="mb-1 font-medium text-[var(--text-secondary)]">限定工作空间</legend>
          <label v-for="ws in workspaces" :key="ws.id" class="filter-check">
            <input
              type="checkbox"
              :checked="selectedWorkspaceIds.includes(ws.id)"
              @change="toggleWorkspace(ws.id)"
            />
            <span class="text-[var(--text-primary)]">{{ ws.name }}</span>
          </label>
        </fieldset>

        <fieldset class="grid gap-1.5 text-xs">
          <legend class="mb-1 font-medium text-[var(--text-secondary)]">最小权限集合</legend>
          <label v-for="perm in ALL_PERMISSIONS" :key="perm.key" class="flex items-start gap-2 cursor-pointer">
            <input
              type="checkbox"
              class="mt-0.5"
              :checked="selectedPermissions.includes(perm.key)"
              @change="togglePermission(perm.key)"
            />
            <span class="min-w-0">
              <span class="font-mono text-[var(--text-primary)]">{{ perm.label }}</span>
              <span class="ml-1.5 text-[var(--text-muted)]">{{ perm.desc }}</span>
            </span>
          </label>
        </fieldset>

        <p v-if="createError" class="wb-error text-xs" role="alert">{{ createError }}</p>

        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" @click="createOpen = false">取消</button>
          <button
            type="submit"
            class="wb-button wb-primary"
            :disabled="!nameDraft.trim() || createMutation.isPending.value"
          >
            生成 MCP Token
          </button>
        </div>
      </form>
    </BaseModal>

    <!-- One-time MCP Token Reveal Modal -->
    <BaseModal
      :open="Boolean(revealedToken)"
      title="一次性显示 MCP Token"
      :subtitle="`连接：${revealedConnectionName}`"
      @close="closeTokenModal"
    >
      <div class="grid gap-3">
        <div class="flex items-start gap-2 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-2.5 text-xs text-[var(--status-yellow)]">
          <ShieldAlert class="mt-0.5 size-4 shrink-0" />
          <span>明文 Token 仅展示这一次。关闭此弹窗后将立即从内存清除，无法再次查看。</span>
        </div>

        <div class="flex items-center gap-2 rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] p-2">
          <KeyRound class="size-4 shrink-0 text-[var(--text-muted)]" />
          <code
            class="min-w-0 flex-1 overflow-x-auto font-mono text-xs text-[var(--text-primary)] select-all"
            data-testid="mcp-plaintext-token"
          >
            {{ revealedToken }}
          </code>
          <button type="button" class="wb-button wb-primary shrink-0" @click="copyToken">
            <Check v-if="copied" class="size-3.5" />
            <Copy v-else class="size-3.5" />
            {{ copied ? '已复制' : '复制' }}
          </button>
        </div>

        <div class="flex justify-end">
          <button type="button" class="wb-button" @click="closeTokenModal">我已妥善保存，关闭</button>
        </div>
      </div>
    </BaseModal>

    <!-- Revoke Confirmation Modal -->
    <BaseModal
      :open="Boolean(revokeTarget)"
      :busy="revokeMutation.isPending.value"
      title="撤销 AI 连接"
      @close="revokeTarget = null"
    >
      <div class="grid gap-3 text-xs">
        <p class="text-[var(--text-secondary)]">
          确认撤销「<strong class="text-[var(--text-primary)]">{{ revokeTarget?.name }}</strong>」的访问权限？撤销后该 MCP Token 将立即失效且不可恢复。
        </p>
        <p v-if="revokeError" class="wb-error" role="alert">{{ revokeError }}</p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button" :disabled="revokeMutation.isPending.value" @click="revokeTarget = null">
            取消
          </button>
          <button
            type="button"
            class="wb-button wb-primary"
            :disabled="revokeMutation.isPending.value"
            @click="confirmRevoke"
          >
            确认撤销
          </button>
        </div>
      </div>
    </BaseModal>
  </section>
</template>
