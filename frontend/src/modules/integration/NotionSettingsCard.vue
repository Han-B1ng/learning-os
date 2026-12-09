<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { CheckCircle2, KeyRound, Link2, ShieldAlert, Unlink } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useDisconnectNotionIntegrationMutation,
  useNotionIntegrationStatusQuery,
  useUpsertNotionIntegrationMutation,
} from '@/api/queries'
import type { UUID } from '@/api/types'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaceId: UUID
}>()

const store = useWorkbenchStore()
const statusQuery = useNotionIntegrationStatusQuery(() => props.workspaceId)
const upsertMutation = useUpsertNotionIntegrationMutation()
const disconnectMutation = useDisconnectNotionIntegrationMutation()

const status = computed(() => statusQuery.data.value ?? null)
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
    store.pushToast('已安全加密并保存 Notion 连接', 'success')
  } catch (err) {
    errorMsg.value = normalizeApiError(err).message
  }
}

async function handleDisconnect() {
  errorMsg.value = ''
  try {
    await disconnectMutation.mutateAsync(props.workspaceId)
    token.value = ''
    externalWorkspaceName.value = ''
    defaultParentPageId.value = ''
    store.pushToast('已断开 Notion 连接', 'success')
  } catch (err) {
    errorMsg.value = normalizeApiError(err).message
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
        已连接 {{ status.maskedHint }}
      </span>
      <span v-else class="rounded-full bg-[var(--bg-subtle)] px-2.5 py-0.5 text-xs text-[var(--text-muted)]">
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

    <form class="space-y-2.5" @submit.prevent="handleSave">
      <label class="block space-y-1 text-xs">
        <span class="flex items-center gap-1 font-medium text-[var(--text-secondary)]">
          <KeyRound class="size-3.5" /> Notion Integration Token
        </span>
        <input
          v-model="token"
          type="password"
          autocomplete="off"
          :placeholder="status?.connected ? `重新输入以更新（当前：${status.maskedHint}）` : 'ntn_...'"
          class="w-full rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2.5 py-1.5 text-xs"
        />
      </label>

      <div class="grid gap-2.5 sm:grid-cols-2">
        <label class="block space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">默认归档父页面 ID 或 URL（可选）</span>
          <input
            v-model="defaultParentPageId"
            type="text"
            placeholder="https://www.notion.so/... 或 32 位页面 ID"
            class="w-full rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2.5 py-1.5 text-xs"
          />
        </label>
        <label class="block space-y-1 text-xs">
          <span class="font-medium text-[var(--text-secondary)]">外部空间备注名（可选）</span>
          <input
            v-model="externalWorkspaceName"
            type="text"
            placeholder="例如：Personal Knowledge Hub"
            class="w-full rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2.5 py-1.5 text-xs"
          />
        </label>
      </div>

      <label class="flex items-center gap-2 text-xs text-[var(--text-secondary)]">
        <input v-model="verifyConnection" type="checkbox" />
        <span>保存前调用 Notion API 验证连通性</span>
      </label>

      <p v-if="errorMsg" class="text-xs text-rose-500">{{ errorMsg }}</p>

      <div class="flex flex-wrap items-center gap-2 pt-1">
        <button
          type="submit"
          class="los-btn-primary text-xs"
          :disabled="upsertMutation.isPending.value || status?.encryptionAvailable === false"
        >
          {{ status?.connected ? '更新连接' : '连接 Notion' }}
        </button>
        <button
          v-if="status?.connected"
          type="button"
          class="los-btn-ghost inline-flex items-center gap-1 text-xs text-rose-500"
          :disabled="disconnectMutation.isPending.value"
          @click="handleDisconnect"
        >
          <Unlink class="size-3.5" /> 解绑移除
        </button>
      </div>
    </form>
  </section>
</template>
