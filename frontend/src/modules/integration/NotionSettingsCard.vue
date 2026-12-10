<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { CheckCircle2, KeyRound, Link2, Settings2, ShieldAlert, Unlink } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useDisconnectNotionIntegrationMutation,
  useNotionIntegrationStatusQuery,
  useUpsertNotionIntegrationMutation,
} from '@/api/queries'
import type { UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaceId: UUID
}>()

const store = useWorkbenchStore()
const statusQuery = useNotionIntegrationStatusQuery(() => props.workspaceId)
const upsertMutation = useUpsertNotionIntegrationMutation()
const disconnectMutation = useDisconnectNotionIntegrationMutation()

const status = computed(() => statusQuery.data.value ?? null)
const configModalOpen = ref(false)
const disconnectModalOpen = ref(false)
const tokenInput = ref<HTMLInputElement | null>(null)
const token = ref('')
const externalWorkspaceName = ref('')
const defaultParentPageId = ref('')
const verifyConnection = ref(true)
const errorMsg = ref('')

watch(
  () => status.value,
  (val) => {
    if (!val) return
    externalWorkspaceName.value = val.externalWorkspaceName ?? ''
    defaultParentPageId.value = val.defaultParentPageId ?? ''
  },
  { immediate: true },
)

function openConfigModal() {
  errorMsg.value = ''
  token.value = ''
  externalWorkspaceName.value = status.value?.externalWorkspaceName ?? ''
  defaultParentPageId.value = status.value?.defaultParentPageId ?? ''
  verifyConnection.value = true
  configModalOpen.value = true
  void nextTick(() => tokenInput.value?.focus())
}

function onConfigKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    void handleSave()
  }
}

async function handleSave() {
  errorMsg.value = ''
  const rawToken = token.value.trim()
  if (!rawToken) {
    errorMsg.value = '请输入 Notion Internal Integration Token'
    return
  }
  try {
    await upsertMutation.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        token: rawToken,
        externalWorkspaceName: externalWorkspaceName.value.trim() || null,
        defaultParentPageId: defaultParentPageId.value.trim() || null,
        verifyConnection: verifyConnection.value,
      },
    })
    token.value = ''
    configModalOpen.value = false
    store.pushToast('已安全加密并保存 Notion 连接', 'success')
  } catch (err) {
    errorMsg.value = normalizeApiError(err).message
  }
}

async function handleConfirmDisconnect() {
  errorMsg.value = ''
  try {
    await disconnectMutation.mutateAsync(props.workspaceId)
    token.value = ''
    externalWorkspaceName.value = ''
    defaultParentPageId.value = ''
    disconnectModalOpen.value = false
    store.pushToast('已断开 Notion 连接', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <section class="los-setting-card space-y-3">
    <div class="flex flex-wrap items-center justify-between gap-2">
      <div class="flex items-center gap-2">
        <Link2 class="size-4 text-[var(--accent)]" />
        <h2 class="m-0">Notion 单向按需连接</h2>
      </div>
      <span
        v-if="status?.connected"
        class="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-xs font-medium text-emerald-600 dark:text-emerald-400"
      >
        <CheckCircle2 class="size-3.5" />
        已连接
      </span>
      <span v-else class="rounded-full bg-[var(--bg-surface-subtle)] px-2.5 py-0.5 text-xs text-[var(--text-muted)]">
        未连接
      </span>
    </div>

    <p class="text-xs text-[var(--text-muted)]">
      仅用于按需搜索关联 Notion 页面、实时预览 Markdown 大纲，以及将任务总结单向归档到指定 Notion 父页面。凭据使用 AES-256-GCM 加密存储，绝不在响应或日志中回显明文。
    </p>

    <div
      v-if="status && !status.encryptionAvailable"
      class="flex items-start gap-2 rounded-md border border-amber-500/40 bg-amber-500/10 p-2.5 text-xs text-amber-700 dark:text-amber-300"
    >
      <ShieldAlert class="mt-0.5 size-4 shrink-0" />
      <span>当前服务端未配置 <code>INTEGRATION_ENCRYPTION_KEY</code>，暂不可保存外部集成凭据。</span>
    </div>

    <!-- Compact Connected Summary -->
    <dl
      v-if="status?.connected"
      class="grid gap-2 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2.5 text-xs sm:grid-cols-3"
    >
      <div class="min-w-0">
        <dt class="text-[11px] text-[var(--text-muted)]">外部空间</dt>
        <dd class="mt-0.5 truncate font-medium text-[var(--text-primary)]">
          {{ status.externalWorkspaceName || '未命名 Notion 空间' }}
        </dd>
      </div>
      <div class="min-w-0">
        <dt class="text-[11px] text-[var(--text-muted)]">凭据摘要</dt>
        <dd class="mt-0.5 truncate font-mono text-[var(--text-secondary)]">
          {{ status.maskedHint || 'ntn_••••' }}
        </dd>
      </div>
      <div class="min-w-0">
        <dt class="text-[11px] text-[var(--text-muted)]">默认归档父页面</dt>
        <dd class="mt-0.5 truncate font-mono text-[var(--text-secondary)]" :title="status.defaultParentPageId ?? undefined">
          {{ status.defaultParentPageId || '未设置（归档时临时选择）' }}
        </dd>
      </div>
    </dl>

    <div class="flex flex-wrap items-center gap-2 pt-0.5">
      <button
        type="button"
        class="wb-button wb-primary"
        :disabled="status?.encryptionAvailable === false"
        @click="openConfigModal"
      >
        <Settings2 class="size-3.5" />
        {{ status?.connected ? '更新配置' : '连接 Notion' }}
      </button>
      <button
        v-if="status?.connected"
        type="button"
        class="wb-button text-rose-500 hover:text-rose-600"
        :disabled="disconnectMutation.isPending.value"
        @click="disconnectModalOpen = true"
      >
        <Unlink class="size-3.5" /> 断开连接
      </button>
    </div>

    <!-- Modal 1: Configure / Update Notion Integration -->
    <BaseModal
      :open="configModalOpen"
      :busy="upsertMutation.isPending.value"
      size="md"
      :title="status?.connected ? '更新 Notion 连接配置' : '连接 Notion Integration'"
      subtitle="凭据将通过 AES-256-GCM 加密存储于服务端，仅按需触发单向请求。"
      @close="configModalOpen = false"
    >
      <form class="space-y-3.5 text-xs" @submit.prevent="handleSave" @keydown="onConfigKeydown">
        <label class="block space-y-1">
          <span class="flex items-center gap-1 font-medium text-[var(--text-secondary)]">
            <KeyRound class="size-3.5" /> Notion Integration Token
          </span>
          <input
            ref="tokenInput"
            v-model="token"
            type="password"
            autocomplete="off"
            :placeholder="status?.connected ? `重新输入以更新（当前：${status.maskedHint}）` : 'ntn_...'"
            class="wb-field w-full text-xs"
          />
        </label>

        <label class="block space-y-1">
          <span class="font-medium text-[var(--text-secondary)]">默认归档父页面 ID 或 URL（可选）</span>
          <input
            v-model="defaultParentPageId"
            type="text"
            placeholder="https://www.notion.so/... 或 32 位页面 ID"
            class="wb-field w-full font-mono text-xs"
          />
        </label>

        <label class="block space-y-1">
          <span class="font-medium text-[var(--text-secondary)]">外部空间备注名（可选）</span>
          <input
            v-model="externalWorkspaceName"
            type="text"
            placeholder="例如：Personal Knowledge Hub"
            class="wb-field w-full text-xs"
          />
        </label>

        <label class="flex cursor-pointer items-center gap-2 text-xs text-[var(--text-secondary)]">
          <input v-model="verifyConnection" type="checkbox" />
          <span>保存前调用 Notion API 验证连通性</span>
        </label>

        <p v-if="errorMsg" class="text-xs text-rose-500" role="alert">{{ errorMsg }}</p>

        <div class="flex items-center justify-between gap-2 border-t border-[var(--border-subtle)] pt-3">
          <span class="text-[11px] text-[var(--text-muted)]">支持 ⌘↵ / Ctrl+Enter 保存</span>
          <div class="flex items-center gap-2">
            <button
              type="button"
              class="wb-button"
              :disabled="upsertMutation.isPending.value"
              @click="configModalOpen = false"
            >
              取消
            </button>
            <button
              type="submit"
              class="wb-button wb-primary"
              :disabled="upsertMutation.isPending.value || status?.encryptionAvailable === false"
            >
              {{ upsertMutation.isPending.value ? '保存中…' : status?.connected ? '保存配置' : '确认连接' }}
            </button>
          </div>
        </div>
      </form>
    </BaseModal>

    <!-- Modal 2: Disconnect Confirmation -->
    <BaseModal
      :open="disconnectModalOpen"
      :busy="disconnectMutation.isPending.value"
      size="sm"
      title="断开 Notion 连接"
      @close="disconnectModalOpen = false"
    >
      <div class="space-y-4 text-xs">
        <p class="leading-relaxed text-[var(--text-secondary)]">
          确定断开当前学习空间的 Notion 连接吗？
          <span class="mt-1 block text-[var(--text-muted)]">
            服务端将立即销毁已加密的 Token 凭据；此前已关联的资料链接与已归档至 Notion 的页面不会被删除。
          </span>
        </p>
        <div class="flex justify-end gap-2">
          <button
            type="button"
            class="wb-button"
            :disabled="disconnectMutation.isPending.value"
            @click="disconnectModalOpen = false"
          >
            取消
          </button>
          <button
            type="button"
            class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
            :disabled="disconnectMutation.isPending.value"
            @click="handleConfirmDisconnect"
          >
            {{ disconnectMutation.isPending.value ? '断开中…' : '确认断开' }}
          </button>
        </div>
      </div>
    </BaseModal>
  </section>
</template>
