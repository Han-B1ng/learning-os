<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, ChevronDown, LogOut, Plus, Settings, ShieldCheck, Users } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { useCreateWorkspaceMutation } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { themeOptions } from '@/modules/workbench/navigation'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  workspaces: WorkspaceResponse[]
  activeWorkspace: WorkspaceResponse | null
  health: string
}>()
const emit = defineEmits<{ switch: [id: string] }>()

const store = useWorkbenchStore()
const session = useOwnerSessionStore()
const create = useCreateWorkspaceMutation()
const menu = ref<HTMLDivElement | null>(null)
const open = ref(false)
const name = ref('')
const prefix = ref('')
const problem = ref('')
const busy = create.isPending
const initials = computed(() => {
  const name = props.activeWorkspace?.name.trim() || 'Learning OS'
  const words = name.split(/[ _-]+/)
  return (words.length > 1 ? words[0]?.[0] + (words[1]?.[0] ?? '') : name.slice(0, 2)).toUpperCase()
})

function showForm() {
  menu.value?.hidePopover()
  name.value = ''
  prefix.value = ''
  problem.value = ''
  open.value = true
}

function switchWorkspace(id: string) {
  menu.value?.hidePopover()
  emit('switch', id)
}

async function handleLogout() {
  menu.value?.hidePopover()
  await session.logout()
}

async function submit() {
  if (busy.value || !open.value || !name.value.trim()) return
  problem.value = ''
  try {
    const workspace = await create.mutateAsync({
      name: name.value.trim(),
      issuePrefix: prefix.value.trim().toUpperCase() || undefined,
    })
    switchWorkspace(workspace.id)
    open.value = false
  } catch (error) {
    problem.value = normalizeApiError(error).message
  }
}

defineExpose({ openCreate: showForm })
</script>

<template>
  <div class="min-w-0 flex-1">
    <button type="button" popovertarget="workspace-menu" class="wb-row w-full text-left" aria-label="账户与工作空间">
      <span class="grid size-6 shrink-0 place-items-center rounded-md bg-[var(--bg-surface-active)] text-[10px]">{{ initials }}</span>
      <span class="min-w-0 flex-1 truncate text-[var(--text-primary)]">{{ activeWorkspace?.name ?? 'Learning OS' }}</span>
      <ChevronDown class="size-4 shrink-0" />
    </button>

    <div id="workspace-menu" ref="menu" popover class="wb-popover workspace-menu">
      <div v-if="session.user" class="mb-2 border-b border-[var(--border-subtle)] px-2 pb-2">
        <div class="flex items-center gap-1.5">
          <span class="truncate text-sm font-medium text-[var(--text-primary)]">{{ session.user.displayName }}</span>
          <span
            v-if="session.isAdmin"
            class="inline-flex shrink-0 items-center rounded bg-[var(--accent)]/15 px-1.5 py-0.5 text-[10px] font-medium text-[var(--accent)]"
          >
            Admin
          </span>
        </div>
        <p class="truncate text-xs text-[var(--text-secondary)]">{{ session.user.email }}</p>
      </div>

      <div class="max-h-44 overflow-y-auto">
        <button v-for="workspace in workspaces" :key="workspace.id" type="button" class="wb-row w-full" @click="switchWorkspace(workspace.id)">
          <span class="flex-1 truncate text-left">{{ workspace.name }}</span>
          <Check v-if="workspace.id === activeWorkspace?.id" class="size-4" aria-label="当前空间" />
        </button>
      </div>
      <button type="button" class="wb-row w-full" @click="showForm()"><Plus class="size-4" /> 新建空间</button>
      <RouterLink to="/settings/account" class="wb-row w-full" @click="menu?.hidePopover()"><ShieldCheck class="size-4" /> 账号与安全</RouterLink>
      <RouterLink v-if="session.isAdmin" to="/settings/admin" class="wb-row w-full" @click="menu?.hidePopover()"><Users class="size-4" /> 用户与邀请管理</RouterLink>
      <RouterLink to="/settings" class="wb-row w-full" @click="menu?.hidePopover()"><Settings class="size-4" /> 设置</RouterLink>
      <button type="button" class="wb-row w-full" :disabled="session.locking" @click="handleLogout">
        <LogOut class="size-4" /> {{ session.locking ? '正在退出…' : '退出登录 / 切换账号' }}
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

    <BaseModal :open="open" :busy="busy" title="新建学习空间" @close="open = false">
      <form class="grid gap-3" @submit.prevent="submit">
        <label class="grid gap-1">空间名称<input v-model="name" autofocus class="wb-field" required maxlength="120" /></label>
        <label class="grid gap-1">
          任务编号前缀
          <input v-model="prefix" class="wb-field font-mono uppercase" pattern="[A-Za-z0-9]{2,12}" maxlength="12" placeholder="LOS" />
        </label>
        <p v-if="problem" role="alert" class="wb-error">{{ problem }}</p>
        <button class="wb-button wb-primary justify-self-end" :disabled="busy || !name.trim()" type="submit">创建空间</button>
      </form>
    </BaseModal>
  </div>
</template>
