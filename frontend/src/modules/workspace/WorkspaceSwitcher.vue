<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, ChevronDown, Pencil, Plus } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { useCreateWorkspaceMutation, useUpdateWorkspaceMutation } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { themeOptions } from '@/modules/workbench/navigation'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaces: WorkspaceResponse[]
  activeWorkspace: WorkspaceResponse | null
  health: string
}>()
const emit = defineEmits<{ switch: [id: string] }>()

const store = useWorkbenchStore()
const create = useCreateWorkspaceMutation()
const update = useUpdateWorkspaceMutation()
const menu = ref<HTMLDivElement | null>(null)
const mode = ref<'create' | 'rename' | null>(null)
const name = ref('')
const prefix = ref('')
const problem = ref('')
const busy = computed(() => create.isPending.value || update.isPending.value)
const initials = computed(() => {
  const name = props.activeWorkspace?.name.trim() || 'Learning OS'
  const words = name.split(/[ _-]+/)
  return (words.length > 1 ? words[0]?.[0] + (words[1]?.[0] ?? '') : name.slice(0, 2)).toUpperCase()
})

function showForm(action: 'create' | 'rename') {
  menu.value?.hidePopover()
  name.value = action === 'rename' ? props.activeWorkspace?.name ?? '' : ''
  prefix.value = action === 'rename' ? props.activeWorkspace?.issuePrefix ?? '' : ''
  problem.value = ''
  mode.value = action
}

function switchWorkspace(id: string) {
  menu.value?.hidePopover()
  emit('switch', id)
}

async function submit() {
  if (busy.value || !mode.value || !name.value.trim()) return
  problem.value = ''
  try {
    if (mode.value === 'create') {
      const workspace = await create.mutateAsync({
        name: name.value.trim(),
        issuePrefix: prefix.value.trim().toUpperCase() || undefined,
      })
      switchWorkspace(workspace.id)
    } else if (props.activeWorkspace) {
      const { id, version } = props.activeWorkspace
      await update.mutateAsync({ workspaceId: id, payload: { name: name.value.trim(), version } })
    }
    mode.value = null
  } catch (error) {
    problem.value = normalizeApiError(error).message
  }
}

defineExpose({ openCreate: () => showForm('create') })
</script>

<template>
  <div class="min-w-0 flex-1">
    <button type="button" popovertarget="workspace-menu" class="wb-row w-full text-left" aria-label="账户与工作空间">
      <span class="grid size-6 shrink-0 place-items-center rounded-md bg-[var(--bg-surface-active)] text-[10px]">{{ initials }}</span>
      <span class="min-w-0 flex-1 truncate text-[var(--text-primary)]">{{ activeWorkspace?.name ?? 'Learning OS' }}</span>
      <ChevronDown class="size-4 shrink-0" />
    </button>

    <div id="workspace-menu" ref="menu" popover class="wb-popover workspace-menu">
      <div class="max-h-44 overflow-y-auto">
        <button v-for="workspace in workspaces" :key="workspace.id" type="button" class="wb-row w-full" @click="switchWorkspace(workspace.id)">
          <span class="flex-1 truncate text-left">{{ workspace.name }}</span>
          <Check v-if="workspace.id === activeWorkspace?.id" class="size-4" aria-label="当前空间" />
        </button>
      </div>
      <button type="button" class="wb-row w-full" @click="showForm('create')"><Plus class="size-4" /> 新建空间</button>
      <button v-if="activeWorkspace" type="button" class="wb-row w-full" @click="showForm('rename')">
        <Pencil class="size-4" /> 空间设置 <span class="ml-auto font-mono text-xs">{{ activeWorkspace.issuePrefix }}</span>
      </button>
      <div class="mt-2 flex items-center justify-between gap-2 px-2 text-xs text-[var(--text-secondary)]">
        <span>Backend API</span><span role="status">{{ health }}</span>
      </div>
      <div class="mt-2 grid grid-cols-3 gap-1" role="group" aria-label="外观">
        <button v-for="option in themeOptions" :key="option.value" type="button" class="wb-button" :aria-pressed="store.theme === option.value" @click="store.setTheme(option.value)">
          {{ option.label }}
        </button>
      </div>
    </div>

    <BaseModal :open="!!mode" :busy="busy" :title="mode === 'create' ? '新建学习空间' : '空间设置'" @close="mode = null">
      <form class="grid gap-3" @submit.prevent="submit">
        <label class="grid gap-1">空间名称<input v-model="name" autofocus class="wb-field" required maxlength="120" /></label>
        <label class="grid gap-1">
          任务编号前缀
          <input v-model="prefix" class="wb-field font-mono uppercase" pattern="[A-Za-z0-9]{2,12}" maxlength="12" placeholder="LOS" :readonly="mode === 'rename'" />
        </label>
        <p v-if="problem" role="alert" class="wb-error">{{ problem }}</p>
        <button class="wb-button wb-primary justify-self-end" :disabled="busy || !name.trim()" type="submit">{{ mode === 'create' ? '创建空间' : '保存' }}</button>
      </form>
    </BaseModal>
  </div>
</template>
