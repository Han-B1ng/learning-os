<script setup lang="ts">
import { Download } from 'lucide-vue-next'
import { ref } from 'vue'
import type { WorkspaceResponse } from '@/api/types'
import { exportWorkspace } from '@/api/workspaces'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{ workspace: WorkspaceResponse }>()
const store = useWorkbenchStore()
const loading = ref(false)

async function download() {
  if (loading.value) return
  loading.value = true
  const { id, issuePrefix } = props.workspace
  try {
    const { blob, disposition } = await exportWorkspace(id)
    const filename = disposition?.match(/\bfilename="?([^";]+)"?/i)?.[1].trim()
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = filename || `${issuePrefix.toLowerCase()}-export.zip`
    document.body.append(link)
    link.click()
    link.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 30_000)
    store.pushToast('已开始下载 Markdown 归档', 'success')
  } catch {
    store.pushToast('无法导出工作空间，请稍后重试', 'error')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="los-setting-card">
    <h2>工作空间导出</h2>
    <p class="los-muted">将知识树、任务、资料和复述记录下载为 Markdown ZIP。</p>
    <button class="wb-button w-fit" type="button" :disabled="loading" @click="download">
      <Download class="size-4" aria-hidden="true" />
      {{ loading ? '正在生成归档…' : '下载 Markdown ZIP' }}
    </button>
  </section>
</template>
