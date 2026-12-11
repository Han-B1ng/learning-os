<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { Check, CheckCircle2, ExternalLink, FileText, Search, Settings } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { searchNotionPages } from '@/api/integrations'
import { useArchiveTaskToNotionMutation, useNotionIntegrationStatusQuery } from '@/api/queries'
import type { NotionArchiveResultResponse, NotionPageSummaryResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'
import { extractNotionPageId } from './notionUtils'

const props = defineProps<{
  open: boolean
  workspaceId: UUID
  taskId: UUID
  taskTitle: string
}>()

const emit = defineEmits<{
  close: []
}>()

const router = useRouter()
const store = useWorkbenchStore()

const statusQuery = useNotionIntegrationStatusQuery(() => (props.open ? props.workspaceId : null))
const archiveMutation = useArchiveTaskToNotionMutation()

const status = computed(() => statusQuery.data.value ?? null)
const searchInput = ref<HTMLInputElement | null>(null)
const query = ref('')
const searching = ref(false)
const searchError = ref('')
const results = ref<NotionPageSummaryResponse[]>([])
const manualParentInput = ref('')
const selectedPageTitle = ref('')
const archiveError = ref('')
const archivedResult = ref<NotionArchiveResultResponse | null>(null)

const resolvedParentPageId = computed(() => extractNotionPageId(manualParentInput.value))

watch(
  () => props.open,
  (isOpen) => {
    if (!isOpen) return
    query.value = ''
    searchError.value = ''
    archiveError.value = ''
    archivedResult.value = null
    selectedPageTitle.value = ''
    results.value = []
    manualParentInput.value = status.value?.defaultParentPageId ?? ''
    void nextTick(() => searchInput.value?.focus())
  },
)

watch(
  () => status.value?.defaultParentPageId,
  (defaultId) => {
    if (props.open && !manualParentInput.value && defaultId) {
      manualParentInput.value = defaultId
    }
  },
)

async function handleSearch() {
  if (searching.value) return
  searching.value = true
  searchError.value = ''
  try {
    results.value = await searchNotionPages(props.workspaceId, {
      query: query.value.trim() || undefined,
      pageSize: 15,
    })
  } catch (err) {
    searchError.value = normalizeApiError(err).message
  } finally {
    searching.value = false
  }
}

function selectPage(page: NotionPageSummaryResponse) {
  manualParentInput.value = page.pageId
  selectedPageTitle.value = page.title
  archiveError.value = ''
}

function goToSettings() {
  emit('close')
  void router.push({ name: 'settings' })
}

async function handleArchive() {
  if (archiveMutation.isPending.value) return
  archiveError.value = ''
  const parentPageId = resolvedParentPageId.value || null
  try {
    const res = await archiveMutation.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: props.taskId,
      payload: parentPageId ? { parentPageId } : undefined,
    })
    archivedResult.value = res
    store.pushToast(`已归档到 Notion：${res.title}`, 'success')
  } catch (err) {
    archiveError.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <BaseModal
    :open="open"
    :busy="archiveMutation.isPending.value"
    size="md"
    title="归档学习总结到 Notion"
    :subtitle="`单向导出任务「${taskTitle}」的结构化摘要到指定 Notion 父页面。`"
    @close="emit('close')"
  >
    <!-- Loading integration status -->
    <p v-if="statusQuery.isLoading.value" class="py-4 text-xs text-[var(--text-muted)]">
      正在检查 Notion 连接状态…
    </p>

    <!-- Not connected state -->
    <div v-else-if="status && !status.connected" class="space-y-4 text-xs">
      <div class="rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3.5 text-[var(--text-secondary)]">
        当前学习空间尚未连接 Notion Integration。请先前往设置页配置 Token 与默认父页面后再进行单向归档。
      </div>
      <div class="flex justify-end gap-2">
        <button type="button" class="wb-button" @click="emit('close')">取消</button>
        <button type="button" class="wb-button wb-primary" @click="goToSettings">
          <Settings class="size-3.5" /> 前往 Settings 连接
        </button>
      </div>
    </div>

    <!-- Archive Success State -->
    <div v-else-if="archivedResult" class="space-y-4 text-xs">
      <div class="flex items-start gap-2.5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3.5">
        <CheckCircle2 class="mt-0.5 size-4 shrink-0 text-emerald-600 dark:text-emerald-400" />
        <div class="min-w-0 space-y-1">
          <div class="font-medium text-[var(--text-primary)]">已成功单向归档到 Notion</div>
          <div class="truncate text-[var(--text-secondary)]">{{ archivedResult.title }}</div>
          <a
            :href="archivedResult.pageUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="inline-flex items-center gap-1 pt-1 font-medium text-[var(--accent)] hover:underline"
          >
            <ExternalLink class="size-3.5" /> 在 Notion 中打开归档页面
          </a>
        </div>
      </div>
      <div class="flex justify-end">
        <button type="button" class="wb-button wb-primary" @click="emit('close')">完成</button>
      </div>
    </div>

    <!-- Connected Archive Form -->
    <div v-else class="space-y-4 text-xs">
      <div class="space-y-2">
        <span class="block font-medium text-[var(--text-secondary)]">在线搜索已授权的 Notion 父页面</span>
        <form class="flex gap-2" @submit.prevent="handleSearch">
          <div class="relative flex-1">
            <Search class="pointer-events-none absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-[var(--text-muted)]" />
            <input
              ref="searchInput"
              v-model="query"
              type="search"
              placeholder="输入 Notion 页面标题关键词…"
              class="wb-field w-full pl-8 text-xs"
            />
          </div>
          <button type="submit" class="wb-button wb-outlined shrink-0" :disabled="searching">
            {{ searching ? '搜索中…' : '搜索' }}
          </button>
        </form>

        <p v-if="searchError" class="text-rose-500" role="alert">{{ searchError }}</p>

        <ul
          v-if="results.length"
          class="max-h-44 divide-y divide-[var(--border-subtle)] overflow-y-auto rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)]"
        >
          <li v-for="page in results" :key="page.pageId">
            <button
              type="button"
              class="flex w-full items-center justify-between gap-2 px-3 py-2 text-left transition-colors hover:bg-[var(--bg-surface-hover)]"
              :class="resolvedParentPageId === extractNotionPageId(page.pageId) ? 'bg-[var(--accent-soft)]' : ''"
              @click="selectPage(page)"
            >
              <span class="min-w-0 flex-1 truncate font-medium text-[var(--text-primary)]">{{ page.title || '未命名页面' }}</span>
              <Check
                v-if="resolvedParentPageId === extractNotionPageId(page.pageId)"
                class="size-3.5 shrink-0 text-[var(--accent)]"
              />
            </button>
          </li>
        </ul>
      </div>

      <label class="block space-y-1">
        <span class="font-medium text-[var(--text-secondary)]">目标父页面 ID 或 Notion URL</span>
        <input
          v-model="manualParentInput"
          type="text"
          placeholder="默认使用空间配置的父页面，或粘贴 Notion 页面链接 / 32 位 ID"
          class="wb-field w-full font-mono text-xs"
          @input="selectedPageTitle = ''"
        />
        <span v-if="selectedPageTitle" class="block text-[11px] text-[var(--accent)]">
          已选父页面：{{ selectedPageTitle }}
        </span>
        <span v-else-if="resolvedParentPageId && resolvedParentPageId !== manualParentInput.trim()" class="block font-mono text-[11px] text-[var(--text-muted)]">
          已自动提取 Page ID：{{ resolvedParentPageId }}
        </span>
      </label>

      <p v-if="archiveError" class="text-rose-500" role="alert">{{ archiveError }}</p>

      <div class="flex justify-end gap-2 border-t border-[var(--border-subtle)] pt-3">
        <button
          type="button"
          class="wb-button"
          :disabled="archiveMutation.isPending.value"
          @click="emit('close')"
        >
          取消
        </button>
        <button
          type="button"
          class="wb-button wb-primary"
          :disabled="archiveMutation.isPending.value"
          @click="handleArchive"
        >
          <FileText class="size-3.5" />
          {{ archiveMutation.isPending.value ? '归档中…' : '确认单向归档' }}
        </button>
      </div>
    </div>
  </BaseModal>
</template>
