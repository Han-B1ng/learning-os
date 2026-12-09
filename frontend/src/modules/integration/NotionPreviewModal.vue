<script setup lang="ts">
import { ref, watch } from 'vue'
import { ExternalLink, RefreshCw } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { previewNotionResource } from '@/api/integrations'
import type { NotionPagePreviewResponse, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import MarkdownContent from '@/modules/tasks/MarkdownContent.vue'

const props = defineProps<{
  open: boolean
  workspaceId: UUID
  resourceId: UUID | null
}>()

const emit = defineEmits<{
  close: []
}>()

const loading = ref(false)
const errorMsg = ref('')
const preview = ref<NotionPagePreviewResponse | null>(null)

async function loadPreview() {
  if (!props.open || !props.resourceId) return
  loading.value = true
  errorMsg.value = ''
  try {
    preview.value = await previewNotionResource(props.workspaceId, props.resourceId)
  } catch (err) {
    errorMsg.value = normalizeApiError(err).message
    preview.value = null
  } finally {
    loading.value = false
  }
}

watch(() => [props.open, props.resourceId] as const, () => {
  void loadPreview()
}, { immediate: true })
</script>

<template>
  <BaseModal :open="open" :title="preview?.title || 'Notion 大纲预览'" @close="emit('close')">
    <div class="space-y-3 text-xs">
      <div v-if="loading" class="py-6 text-center text-[var(--text-muted)]">正在按需拉取 Notion 页面大纲…</div>
      <div v-else-if="errorMsg" class="rounded border border-rose-500/30 bg-rose-500/10 p-3 text-rose-500">
        {{ errorMsg }}
      </div>
      <template v-else-if="preview">
        <div class="flex items-center justify-between gap-2 text-[11px] text-[var(--text-muted)]">
          <span>同步时间：{{ new Date(preview.syncedAt).toLocaleString() }}</span>
          <div class="flex items-center gap-2">
            <button type="button" class="los-btn-ghost inline-flex items-center gap-1 px-2 py-0.5 text-[11px]" @click="loadPreview">
              <RefreshCw class="size-3" /> 刷新
            </button>
            <a
              :href="preview.url"
              target="_blank"
              rel="noopener noreferrer"
              class="inline-flex items-center gap-1 text-[var(--accent)] hover:underline"
            >
              <ExternalLink class="size-3" /> 在 Notion 中打开
            </a>
          </div>
        </div>
        <div class="max-h-96 overflow-y-auto rounded border border-[var(--border)] bg-[var(--bg-subtle)]/40 p-3">
          <MarkdownContent v-if="preview.markdownSummary" :text="preview.markdownSummary" :nodes="[]" />
          <p v-else class="text-[var(--text-muted)]">该页面暂无可提取的文本块。</p>
        </div>
        <p v-if="preview.truncated" class="text-[11px] text-[var(--text-muted)]">
          仅展示前 50 个内容块，完整内容请在 Notion 中查看。
        </p>
      </template>
    </div>
  </BaseModal>
</template>
