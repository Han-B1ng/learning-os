<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { CheckCircle2, FileArchive, FileText, RotateCcw, Upload } from 'lucide-vue-next'
import { computed, ref } from 'vue'
import { normalizeApiError } from '@/api/client'
import { queryKeys } from '@/api/queries'
import type { WorkspaceImportItem, WorkspaceImportResponse, WorkspaceResponse } from '@/api/types'
import { importWorkspaceMarkdown } from '@/api/workspaces'
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{ workspace: WorkspaceResponse }>()
const store = useWorkbenchStore()
const queryClient = useQueryClient()
const { readonly: readOnly } = useWorkspaceRole(() => props.workspace.id)

const fileInputRef = ref<HTMLInputElement | null>(null)
const selectedFiles = ref<File[]>([])
const dragging = ref(false)
const previewing = ref(false)
const importing = ref(false)
const error = ref('')
const previewResult = ref<WorkspaceImportResponse | null>(null)
const lastImportResult = ref<WorkspaceImportResponse | null>(null)

const busy = computed(() => previewing.value || importing.value)

const selectionLabel = computed(() => {
  if (selectedFiles.value.length === 0) return ''
  if (selectedFiles.value.length === 1) return selectedFiles.value[0]!.name
  return `已选择 ${selectedFiles.value.length} 个文件`
})

const hasImportableContent = computed(() => {
  const p = previewResult.value
  if (!p) return false
  return p.nodesToCreate > 0 || p.tasksToCreate > 0 || p.linksToCreate > 0 || p.items.length > 0
})

const previewItems = computed(() => previewResult.value?.items.slice(0, 8) ?? [])

function kindLabel(item: WorkspaceImportItem): string {
  if (item.kind === 'node') return item.reused ? '复用节点' : '新建节点'
  if (item.kind === 'node_description') return '节点说明'
  if (item.kind === 'inbox_task') return '收件箱'
  return '任务'
}

function buildFormData(files: File[]): FormData {
  const formData = new FormData()
  if (files.length === 1 && files[0]!.name.toLowerCase().endsWith('.zip')) {
    formData.append('file', files[0]!, files[0]!.name)
  } else {
    for (const file of files) {
      const relative = (file as File & { webkitRelativePath?: string }).webkitRelativePath || file.name
      formData.append('files', file, relative)
    }
  }
  return formData
}

function openPicker() {
  if (busy.value) return
  fileInputRef.value?.click()
}

function resetSelection() {
  selectedFiles.value = []
  previewResult.value = null
  error.value = ''
  if (fileInputRef.value) {
    fileInputRef.value.value = ''
  }
}

async function handleFiles(fileList: FileList | File[] | null) {
  if (!fileList || busy.value) return
  const files = Array.from(fileList)
  if (files.length === 0) return

  selectedFiles.value = files
  previewResult.value = null
  lastImportResult.value = null
  error.value = ''
  previewing.value = true

  try {
    const result = await importWorkspaceMarkdown(props.workspace.id, buildFormData(files), { preview: true })
    previewResult.value = result
  } catch (err) {
    error.value = normalizeApiError(err).message || '无法解析导入文件，请检查格式后重试'
    selectedFiles.value = []
  } finally {
    previewing.value = false
    if (fileInputRef.value) {
      fileInputRef.value.value = ''
    }
  }
}

function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  void handleFiles(input.files)
}

function onDrop(event: DragEvent) {
  dragging.value = false
  if (busy.value) return
  void handleFiles(event.dataTransfer?.files ?? null)
}

async function confirmImport() {
  if (busy.value || selectedFiles.value.length === 0 || !previewResult.value) return
  importing.value = true
  error.value = ''

  try {
    const wsId = props.workspace.id
    const result = await importWorkspaceMarkdown(wsId, buildFormData(selectedFiles.value), { preview: false })
    lastImportResult.value = result
    previewResult.value = null
    selectedFiles.value = []

    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['workspaces', wsId, 'tree'] }),
      queryClient.invalidateQueries({ queryKey: ['workspaces', wsId, 'tasks'] }),
      queryClient.invalidateQueries({ queryKey: ['workspaces', wsId, 'graph'] }),
      queryClient.invalidateQueries({ queryKey: queryKeys.inboxRoot(wsId) }),
    ])

    store.pushToast(
      `导入完成：新建 ${result.nodesCreated} 个节点、${result.tasksCreated} 条任务、${result.linksCreated} 条关联`,
      'success',
    )
  } catch (err) {
    const message = normalizeApiError(err).message || '导入失败，请稍后重试'
    error.value = message
    store.pushToast(message, 'error')
  } finally {
    importing.value = false
  }
}
</script>

<template>
  <section v-if="!readOnly" class="los-setting-card">
    <header class="flex flex-wrap items-center justify-between gap-2">
      <h2>Markdown / Obsidian 导入</h2>
      <span class="font-mono text-[11px] text-[var(--text-secondary)]">.ZIP / .MD · ≤ 25 MB</span>
    </header>
    <p class="los-muted">
      上传 Obsidian 知识库 ZIP 归档或多个 Markdown 文件，自动映射文件夹为知识节点、解析 YAML Frontmatter 与
      <code>[[双向链接]]</code>。
    </p>

    <input
      ref="fileInputRef"
      type="file"
      class="sr-only"
      accept=".zip,.md,application/zip,text/markdown"
      multiple
      aria-label="选择 Markdown 或 ZIP 文件"
      @change="onFileChange"
    />

    <div
      class="los-import-dropzone"
      :class="{ 'is-dragging': dragging, 'is-disabled': busy }"
      role="button"
      tabindex="0"
      aria-label="拖放或选择 Markdown / ZIP 文件"
      @click="openPicker"
      @keydown.enter.prevent="openPicker"
      @keydown.space.prevent="openPicker"
      @dragover.prevent="dragging = true"
      @dragleave.prevent="dragging = false"
      @drop.prevent="onDrop"
    >
      <div class="flex items-center gap-2 text-[var(--text-primary)]">
        <FileArchive v-if="selectionLabel.toLowerCase().endsWith('.zip')" class="size-4 shrink-0" aria-hidden="true" />
        <FileText v-else-if="selectionLabel" class="size-4 shrink-0" aria-hidden="true" />
        <Upload v-else class="size-4 shrink-0" aria-hidden="true" />
        <span class="font-medium">
          {{ previewing ? '正在解析目录结构…' : selectionLabel || '拖放 .zip 归档或 .md 文件到此处，或点击选择' }}
        </span>
      </div>
      <span class="los-muted text-[12px]">
        自动跳过 .obsidian / __MACOSX / .DS_Store，同名文件夹智能复用
      </span>
    </div>

    <p v-if="error" role="alert" class="wb-error">{{ error }}</p>

    <div v-if="previewResult" class="los-import-preview" data-testid="import-preview">
      <div class="los-import-metrics">
        <div class="los-import-metric">
          <span class="los-muted">新建节点</span>
          <strong class="font-mono">{{ previewResult.nodesToCreate }}</strong>
        </div>
        <div class="los-import-metric">
          <span class="los-muted">复用节点</span>
          <strong class="font-mono">{{ previewResult.nodesReused }}</strong>
        </div>
        <div class="los-import-metric">
          <span class="los-muted">新建任务</span>
          <strong class="font-mono">{{ previewResult.tasksToCreate }}</strong>
        </div>
        <div class="los-import-metric">
          <span class="los-muted">知识关联</span>
          <strong class="font-mono">{{ previewResult.linksToCreate }}</strong>
        </div>
      </div>

      <p v-if="previewResult.skippedFiles.length > 0" class="los-muted text-[12px]">
        已自动跳过 {{ previewResult.skippedFiles.length }} 个非 Markdown 或系统文件
      </p>

      <ul v-if="previewItems.length > 0" class="los-import-item-list">
        <li v-for="item in previewItems" :key="`${item.kind}:${item.path}`" class="los-import-item-row">
          <span class="los-import-badge">{{ kindLabel(item) }}</span>
          <span class="truncate text-[var(--text-primary)]">{{ item.name }}</span>
          <span class="ml-auto truncate font-mono text-[11px] text-[var(--text-secondary)]">{{ item.path }}</span>
        </li>
      </ul>
      <p v-if="previewResult.items.length > previewItems.length" class="los-muted text-[11px]">
        … 另有 {{ previewResult.items.length - previewItems.length }} 项
      </p>

      <div class="flex flex-wrap items-center justify-end gap-2 pt-1">
        <button type="button" class="wb-button wb-outlined" :disabled="busy" @click="resetSelection">
          <RotateCcw class="size-3.5" aria-hidden="true" />
          重新选择
        </button>
        <button
          type="button"
          class="wb-button wb-primary"
          :disabled="busy || !hasImportableContent"
          @click="confirmImport"
        >
          <Upload class="size-3.5" aria-hidden="true" />
          {{ importing ? '正在导入…' : '确认导入' }}
        </button>
      </div>
    </div>

    <div v-else-if="lastImportResult" class="flex items-center gap-2 text-[12px] text-[var(--text-secondary)]" role="status">
      <CheckCircle2 class="size-4 shrink-0 text-[var(--status-green)]" aria-hidden="true" />
      <span>
        上次导入：新建 {{ lastImportResult.nodesCreated }} 个节点（复用 {{ lastImportResult.nodesReused }} 个）、{{
          lastImportResult.tasksCreated
        }}
        条任务、{{ lastImportResult.linksCreated }} 条关联
      </span>
    </div>
  </section>
</template>

<style scoped>
.los-import-dropzone {
  display: grid;
  gap: 4px;
  justify-items: start;
  padding: 14px 16px;
  border-radius: 10px;
  border: 1px dashed var(--border-strong);
  background: var(--bg-surface-subtle);
  cursor: pointer;
  transition: border-color 140ms ease, background-color 140ms ease;
}
.los-import-dropzone:hover,
.los-import-dropzone.is-dragging {
  border-color: var(--accent);
  background: var(--bg-surface-active);
}
.los-import-dropzone.is-disabled {
  opacity: 0.65;
  cursor: wait;
}
.los-import-preview {
  display: grid;
  gap: 10px;
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface-subtle);
}
.los-import-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}
.los-import-metric {
  display: grid;
  gap: 2px;
  padding: 8px 10px;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 12px;
}
.los-import-metric strong {
  font-size: 16px;
  color: var(--text-primary);
}
.los-import-item-list {
  display: grid;
  gap: 4px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.los-import-item-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: 12px;
}
.los-import-badge {
  flex: none;
  padding: 1px 6px;
  border-radius: 5px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 11px;
}
@media (max-width: 560px) {
  .los-import-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
