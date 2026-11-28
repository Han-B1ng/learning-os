<script setup lang="ts">
import { computed, ref } from 'vue'
import { Layers, Pencil, Plus } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCreateWorkspaceMutation,
  useUpdateWorkspaceMutation,
} from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaces: WorkspaceResponse[]
  activeWorkspace: WorkspaceResponse | null
}>()

const store = useWorkbenchStore()
const createMutation = useCreateWorkspaceMutation()
const updateMutation = useUpdateWorkspaceMutation()

const createOpen = ref(false)
const createName = ref('')
const createError = ref('')

const renameOpen = ref(false)
const renameName = ref('')
const renameError = ref('')

const selectedId = computed({
  get: () => props.activeWorkspace?.id ?? '',
  set: (val: string) => {
    if (val) store.setActiveWorkspaceId(val)
  },
})

function openCreate() {
  createName.value = ''
  createError.value = ''
  createOpen.value = true
}

function openRename() {
  if (!props.activeWorkspace) return
  renameName.value = props.activeWorkspace.name
  renameError.value = ''
  renameOpen.value = true
}

async function submitCreate() {
  const name = createName.value.trim()
  if (!name) {
    createError.value = '请输入空间名称'
    return
  }
  createError.value = ''
  try {
    const created = await createMutation.mutateAsync({ name })
    store.setActiveWorkspaceId(created.id)
    store.pushToast(`已创建学习空间「${created.name}」`, 'success')
    createOpen.value = false
  } catch (err) {
    createError.value = normalizeApiError(err).message
  }
}

async function submitRename() {
  if (!props.activeWorkspace) return
  const name = renameName.value.trim()
  if (!name) {
    renameError.value = '空间名称不能为空'
    return
  }
  renameError.value = ''
  try {
    const updated = await updateMutation.mutateAsync({
      workspaceId: props.activeWorkspace.id,
      payload: {
        name,
        version: props.activeWorkspace.version,
      },
    })
    store.pushToast(`空间已重命名为「${updated.name}」`, 'success')
    renameOpen.value = false
  } catch (err) {
    renameError.value = normalizeApiError(err).message
  }
}

defineExpose({ openCreate })
</script>

<template>
  <div class="border-b border-[var(--border-subtle)] p-2.5">
    <div class="flex items-center gap-1.5">
      <div
        class="flex h-6 w-6 shrink-0 items-center justify-center rounded-md bg-[var(--accent)] text-white"
        aria-hidden="true"
      >
        <Layers class="h-3.5 w-3.5" />
      </div>

      <select
        v-if="workspaces.length > 0"
        v-model="selectedId"
        aria-label="切换学习空间"
        class="min-w-0 flex-1 truncate rounded-md border border-transparent bg-transparent px-1.5 py-1 text-xs font-semibold text-[var(--text-primary)] hover:border-[var(--border-subtle)] hover:bg-[var(--bg-surface-hover)]"
      >
        <option v-for="ws in workspaces" :key="ws.id" :value="ws.id">
          {{ ws.name }}
        </option>
      </select>
      <span v-else class="flex-1 truncate px-1 text-xs font-semibold text-[var(--text-muted)]">
        未创建空间
      </span>

      <button
        v-if="activeWorkspace"
        type="button"
        class="flex h-6 w-6 shrink-0 items-center justify-center rounded-md text-[var(--text-muted)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="重命名当前空间"
        aria-label="重命名当前空间"
        @click="openRename"
      >
        <Pencil class="h-3.5 w-3.5" />
      </button>

      <button
        type="button"
        class="flex h-6 w-6 shrink-0 items-center justify-center rounded-md text-[var(--text-muted)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
        title="新建学习空间"
        aria-label="新建学习空间"
        @click="openCreate"
      >
        <Plus class="h-3.5 w-3.5" />
      </button>
    </div>

    <!-- Create Workspace Modal -->
    <BaseModal
      :open="createOpen"
      title="新建学习空间"
      subtitle="每个 Workspace 拥有独立的知识树、图谱、Inbox 与默认 6 态工作流"
      @close="createOpen = false"
    >
      <form class="space-y-3" @submit.prevent="submitCreate">
        <div>
          <label class="block text-xs font-medium text-[var(--text-secondary)]" for="ws-create-name">
            空间名称
          </label>
          <input
            id="ws-create-name"
            v-model="createName"
            type="text"
            maxlength="120"
            autofocus
            placeholder="例如：Computer Science / Me"
            class="mt-1.5 w-full rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] px-3 py-1.5 text-sm text-[var(--text-primary)] placeholder:text-[var(--text-muted)]"
          />
        </div>

        <p v-if="createError" class="text-xs text-red-600 dark:text-red-400">
          {{ createError }}
        </p>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="rounded-md border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
            @click="createOpen = false"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="createMutation.isPending.value"
            class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            {{ createMutation.isPending.value ? '创建中…' : '创建空间' }}
          </button>
        </div>
      </form>
    </BaseModal>

    <!-- Rename Workspace Modal -->
    <BaseModal
      :open="renameOpen"
      title="重命名学习空间"
      :subtitle="activeWorkspace ? `当前版本 v${activeWorkspace.version}` : ''"
      @close="renameOpen = false"
    >
      <form class="space-y-3" @submit.prevent="submitRename">
        <div>
          <label class="block text-xs font-medium text-[var(--text-secondary)]" for="ws-rename-name">
            空间名称
          </label>
          <input
            id="ws-rename-name"
            v-model="renameName"
            type="text"
            maxlength="120"
            autofocus
            class="mt-1.5 w-full rounded-md border border-[var(--border-strong)] bg-[var(--bg-app)] px-3 py-1.5 text-sm text-[var(--text-primary)]"
          />
        </div>

        <p v-if="renameError" class="text-xs text-red-600 dark:text-red-400">
          {{ renameError }}
        </p>

        <div class="flex justify-end gap-2 pt-1">
          <button
            type="button"
            class="rounded-md border border-[var(--border-strong)] px-3 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
            @click="renameOpen = false"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="updateMutation.isPending.value"
            class="rounded-md bg-[var(--accent)] px-3 py-1.5 text-xs font-medium text-white hover:opacity-90 disabled:opacity-50"
          >
            {{ updateMutation.isPending.value ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </BaseModal>
  </div>
</template>
