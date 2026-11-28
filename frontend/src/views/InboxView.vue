<script setup lang="ts">
import { computed, ref } from 'vue'
import { AlertCircle, ArrowRight, Inbox, Loader2, Send } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCaptureInboxMutation,
  useInboxQuery,
  useKnowledgeTreeQuery,
  useOrganizeTaskMutation,
} from '@/api/queries'
import type { InboxTaskResponse, UUID } from '@/api/types'
import { flattenKnowledgeTree } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const store = useWorkbenchStore()
const workspaceId = computed(() => store.activeWorkspaceId)

const inboxQuery = useInboxQuery(workspaceId)
const treeQuery = useKnowledgeTreeQuery(workspaceId)
const captureMutation = useCaptureInboxMutation()
const organizeMutation = useOrganizeTaskMutation()

const titleInput = ref('')
const descInput = ref('')
const showDesc = ref(false)
const captureError = ref('')

const items = computed(() => inboxQuery.data.value ?? [])
const flatNodes = computed(() => flattenKnowledgeTree(treeQuery.data.value ?? []))

async function submitCapture() {
  const wsId = workspaceId.value
  const title = titleInput.value.trim()
  if (!wsId) return
  if (!title) {
    captureError.value = '请输入想法或任务标题'
    return
  }
  captureError.value = ''
  try {
    await captureMutation.mutateAsync({
      workspaceId: wsId,
      payload: {
        title,
        description: descInput.value.trim() || undefined,
      },
    })
    titleInput.value = ''
    descInput.value = ''
    showDesc.value = false
    store.pushToast(`已保存到 Inbox：「${title}」`, 'success')
  } catch (err) {
    captureError.value = normalizeApiError(err).message
  }
}

async function assignToNode(task: InboxTaskResponse, targetNodeId: UUID) {
  const wsId = workspaceId.value
  if (!wsId || !targetNodeId) return
  try {
    await organizeMutation.mutateAsync({
      workspaceId: wsId,
      taskId: task.id,
      payload: {
        nodeId: targetNodeId,
        version: task.version,
      },
    })
    const nodeName = flatNodes.value.find((n) => n.id === targetNodeId)?.name ?? '目标板块'
    store.pushToast(`已将「${task.title}」归入「${nodeName}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function formatDateTime(iso: string): string {
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}
</script>

<template>
  <div class="mx-auto flex h-full max-w-3xl flex-col px-6 py-5">
    <!-- Quick Capture Composer -->
    <section
      class="rounded-lg border border-[var(--border-strong)] bg-[var(--bg-surface)] p-3.5 shadow-xs"
      aria-label="快速捕获到 Inbox"
    >
      <form class="space-y-2.5" @submit.prevent="submitCapture">
        <div class="flex items-center gap-2">
          <input
            v-model="titleInput"
            type="text"
            maxlength="300"
            placeholder="一句话记录学习想法或待整理任务，按 Enter 立即捕获…"
            aria-label="Inbox 任务标题"
            class="min-w-0 flex-1 bg-transparent text-sm text-[var(--text-primary)] outline-none placeholder:text-[var(--text-muted)]"
          />
          <button
            type="submit"
            :disabled="!titleInput.trim() || captureMutation.isPending.value"
            class="inline-flex shrink-0 items-center gap-1.5 rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-40"
          >
            <Loader2 v-if="captureMutation.isPending.value" class="h-3.5 w-3.5 animate-spin" />
            <Send v-else class="h-3.5 w-3.5" />
            <span>捕获</span>
          </button>
        </div>

        <textarea
          v-if="showDesc"
          v-model="descInput"
          rows="2"
          placeholder="补充说明（可选，支持 Markdown）…"
          class="w-full rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] px-2.5 py-1.5 text-xs text-[var(--text-primary)] placeholder:text-[var(--text-muted)]"
        />

        <div class="flex items-center justify-between text-[11px] text-[var(--text-muted)]">
          <span>默认进入未归属 Inbox（Backlog 状态，不计入图谱板块统计）</span>
          <button
            type="button"
            class="hover:text-[var(--text-primary)]"
            @click="showDesc = !showDesc"
          >
            {{ showDesc ? '收起备注' : '+ 添加备注' }}
          </button>
        </div>

        <p v-if="captureError" class="text-xs text-red-600 dark:text-red-400">
          {{ captureError }}
        </p>
      </form>
    </section>

    <!-- Inbox List -->
    <section class="mt-5 flex min-h-0 flex-1 flex-col">
      <div class="flex items-center justify-between pb-2.5">
        <h2 class="text-xs font-semibold uppercase tracking-wider text-[var(--text-muted)]">
          未归属条目 ({{ items.length }})
        </h2>
        <button
          type="button"
          class="text-xs text-[var(--text-muted)] hover:text-[var(--text-primary)]"
          @click="inboxQuery.refetch()"
        >
          刷新
        </button>
      </div>

      <div class="flex-1 overflow-y-auto">
        <div
          v-if="inboxQuery.isLoading.value"
          class="flex items-center justify-center gap-2 py-12 text-xs text-[var(--text-muted)]"
        >
          <Loader2 class="h-4 w-4 animate-spin" />
          <span>加载 Inbox…</span>
        </div>

        <div
          v-else-if="inboxQuery.isError.value"
          class="rounded-lg border border-red-500/30 bg-red-500/10 p-4 text-xs text-red-600 dark:text-red-400"
        >
          <div class="flex items-center gap-1.5 font-medium">
            <AlertCircle class="h-4 w-4" />
            <span>Inbox 加载失败</span>
          </div>
          <p class="mt-1">{{ normalizeApiError(inboxQuery.error.value).message }}</p>
          <button
            type="button"
            class="mt-2.5 rounded border border-current/30 px-2.5 py-1 text-xs hover:bg-current/10"
            @click="inboxQuery.refetch()"
          >
            重试
          </button>
        </div>

        <div
          v-else-if="items.length === 0"
          class="rounded-lg border border-dashed border-[var(--border-strong)] bg-[var(--bg-surface)]/50 py-14 text-center"
        >
          <Inbox class="mx-auto h-7 w-7 text-[var(--text-muted)]" />
          <p class="mt-2.5 text-sm font-medium text-[var(--text-primary)]">Inbox 已清空</p>
          <p class="mt-1 text-xs text-[var(--text-muted)]">
            在上方输入框或顶部快捷栏（⌘K）输入想法并回车，即可随时捕获。
          </p>
        </div>

        <ul
          v-else
          class="divide-y divide-[var(--border-subtle)] rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]"
        >
          <li
            v-for="item in items"
            :key="item.id"
            class="flex items-center justify-between gap-3 px-3.5 py-2.5 hover:bg-[var(--bg-surface-hover)]/60"
          >
            <div class="min-w-0 flex-1">
              <div class="text-sm font-medium text-[var(--text-primary)]">
                {{ item.title }}
              </div>
              <p
                v-if="item.description"
                class="mt-0.5 truncate text-xs text-[var(--text-secondary)]"
              >
                {{ item.description }}
              </p>
              <div class="mt-1 flex items-center gap-2 text-[11px] text-[var(--text-muted)]">
                <span class="rounded bg-[var(--bg-surface-subtle)] px-1.5 py-0.5">Backlog · 未归属</span>
                <span class="tabular-nums font-mono">{{ formatDateTime(item.createdAt) }}</span>
              </div>
            </div>

            <!-- Assign to Knowledge Node -->
            <div v-if="flatNodes.length > 0" class="flex shrink-0 items-center gap-1.5">
              <ArrowRight class="h-3.5 w-3.5 text-[var(--text-muted)]" />
              <select
                aria-label="归入知识板块"
                class="max-w-44 truncate rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] px-2 py-1 text-xs text-[var(--text-secondary)]"
                :disabled="organizeMutation.isPending.value"
                @change="assignToNode(item, ($event.target as HTMLSelectElement).value)"
              >
                <option value="" selected disabled>归入知识板块…</option>
                <option v-for="opt in flatNodes" :key="opt.id" :value="opt.id">
                  {{ opt.pathLabel }}
                </option>
              </select>
            </div>
          </li>
        </ul>
      </div>
    </section>
  </div>
</template>
