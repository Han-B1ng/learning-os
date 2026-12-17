<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, ChevronDown, Plus } from 'lucide-vue-next'
import type { WorkspaceResponse } from '@/api/types'
import CreateWorkspaceModal from './CreateWorkspaceModal.vue'

const props = defineProps<{
  workspaces: WorkspaceResponse[]
  activeWorkspace: WorkspaceResponse | null
}>()
const emit = defineEmits<{ switch: [id: string] }>()

const menu = ref<HTMLDivElement | null>(null)
const createOpen = ref(false)

const initials = computed(() => {
  const name = props.activeWorkspace?.name.trim() || 'Learning OS'
  const words = name.split(/[ _-]+/)
  return (words.length > 1 ? words[0]?.[0] + (words[1]?.[0] ?? '') : name.slice(0, 2)).toUpperCase()
})

function showForm() {
  menu.value?.hidePopover()
  createOpen.value = true
}

function switchWorkspace(id: string) {
  menu.value?.hidePopover()
  emit('switch', id)
}

function handleCreated(workspace: WorkspaceResponse) {
  switchWorkspace(workspace.id)
}

defineExpose({ openCreate: showForm })
</script>

<template>
  <div class="min-w-0 flex-1">
    <button
      type="button"
      popovertarget="workspace-menu"
      class="wb-row w-full text-left"
      aria-label="切换学习空间"
    >
      <span
        class="grid size-6 shrink-0 place-items-center rounded-md border border-[var(--border-strong)] bg-[var(--bg-surface-active)] font-mono text-[10px] font-semibold text-[var(--text-primary)]"
        style="box-shadow: inset 0 1px 0 var(--rim-light)"
      >
        {{ initials }}
      </span>
      <span class="min-w-0 flex-1 truncate text-[13.5px] font-semibold text-[var(--text-primary)]">
        {{ activeWorkspace?.name ?? 'Learning OS' }}
      </span>
      <ChevronDown class="size-4 shrink-0 text-[var(--text-muted)]" />
    </button>

    <div id="workspace-menu" ref="menu" popover class="wb-popover workspace-menu">
      <div class="px-2 pb-1.5 pt-1 text-[11px] font-medium text-[var(--text-muted)]">学习空间</div>
      <div class="max-h-52 overflow-y-auto">
        <button
          v-for="workspace in workspaces"
          :key="workspace.id"
          type="button"
          class="wb-row w-full"
          @click="switchWorkspace(workspace.id)"
        >
          <span class="min-w-0 flex-1 truncate text-left text-[var(--text-primary)]">{{ workspace.name }}</span>
          <span
            v-if="workspace.issuePrefix"
            class="shrink-0 rounded border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-1.5 py-0.5 font-mono text-[10px] tracking-wider text-[var(--text-muted)]"
          >
            {{ workspace.issuePrefix }}
          </span>
          <Check v-if="workspace.id === activeWorkspace?.id" class="size-4 shrink-0 text-[var(--accent)]" aria-label="当前空间" />
        </button>
      </div>
      <div class="mt-1 border-t border-[var(--border-subtle)] pt-1">
        <button type="button" class="wb-row w-full" @click="showForm()">
          <Plus class="size-4 shrink-0" /> 新建空间
        </button>
      </div>
    </div>

    <CreateWorkspaceModal :open="createOpen" @close="createOpen = false" @created="handleCreated" />
  </div>
</template>
