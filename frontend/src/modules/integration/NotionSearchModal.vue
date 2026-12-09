<script setup lang="ts">
import { ref } from 'vue'
import { ExternalLink, Link2, Search } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { searchNotionPages } from '@/api/integrations'
import { useCreateResourceMutation } from '@/api/queries'
import type { NotionPageSummaryResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  open: boolean
  workspaceId: UUID
  nodeId?: UUID | null
  taskId?: UUID | null
}>()

const emit = defineEmits<{
  close: []
}>()

const store = useWorkbenchStore()
const createResource = useCreateResourceMutation()
const query = ref('')
const loading = ref(false)
const errorMsg = ref('')
const results = ref<NotionPageSummaryResponse[]>([])

async function handleSearch() {
  loading.value = true
  errorMsg.value = ''
  try {
    results.value = await searchNotionPages(props.workspaceId, {
      query: query.value.trim() || undefined,
      pageSize: 20,
    })
  } catch (err) {
    errorMsg.value = normalizeApiError(err).message
  } finally {
    loading.value = false
  }
}

async function handleAttach(page: NotionPageSummaryResponse) {
  try {
    await createResource.mutateAsync({
      workspaceId: props.workspaceId,
      args: [
        {
          nodeId: props.nodeId ?? null,
          taskId: props.taskId ?? null,
          title: page.title || 'Notion Page',
          url: page.url,
          resourceType: 'note',
        },
      ],
    })
    store.pushToast(`已关联 Notion 页面「${page.title}」`, 'success')
    emit('close')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <BaseModal :open="open" title="从 Notion 搜索并关联页面" @close="emit('close')">
    <div class="space-y-3 text-xs">
      <form class="flex gap-2" @submit.prevent="handleSearch">
        <input
          v-model="query"
          type="text"
          placeholder="输入 Notion 页面标题关键词…"
          class="flex-1 rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2.5 py-1.5 text-xs"
        />
        <button type="submit" class="los-btn-primary inline-flex items-center gap-1 text-xs" :disabled="loading">
          <Search class="size-3.5" /> {{ loading ? '搜索中…' : '搜索' }}
        </button>
      </form>

      <p v-if="errorMsg" class="text-rose-500">{{ errorMsg }}</p>

      <div v-if="results.length" class="max-h-72 space-y-1.5 overflow-y-auto">
        <div
          v-for="page in results"
          :key="page.pageId"
          class="flex items-center justify-between gap-2 rounded border border-[var(--border)] px-2.5 py-2"
        >
          <div class="min-w-0 flex-1">
            <div class="truncate font-medium text-[var(--text-primary)]">{{ page.title }}</div>
            <a
              :href="page.url"
              target="_blank"
              rel="noopener noreferrer"
              class="inline-flex items-center gap-1 text-[11px] text-[var(--text-muted)] hover:underline"
            >
              <ExternalLink class="size-3" /> 打开原页面
            </a>
          </div>
          <button
            type="button"
            class="los-btn-ghost inline-flex items-center gap-1 text-xs"
            :disabled="createResource.isPending.value"
            @click="handleAttach(page)"
          >
            <Link2 class="size-3.5" /> 关联
          </button>
        </div>
      </div>
      <p v-else-if="!loading && !errorMsg" class="text-[var(--text-muted)]">
        点击搜索以按需拉取当前 Notion Integration 有权访问的页面。
      </p>
    </div>
  </BaseModal>
</template>
