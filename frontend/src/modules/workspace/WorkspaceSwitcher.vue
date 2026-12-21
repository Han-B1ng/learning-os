<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, ChevronDown, Plus, Users } from 'lucide-vue-next'
import { useTeamsQuery, useWorkspaceGroupsQuery } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import CreateWorkspaceModal from './CreateWorkspaceModal.vue'

const props = defineProps<{
  workspaces: WorkspaceResponse[]
  activeWorkspace: WorkspaceResponse | null
}>()
const emit = defineEmits<{ switch: [id: string] }>()

const menu = ref<HTMLDivElement | null>(null)
const createOpen = ref(false)
const scope = ref('all')
const teams = useTeamsQuery()
const groups = useWorkspaceGroupsQuery()
const contexts = computed(() => [
  { id: 'all', name: '全部' }, { id: 'personal', name: '个人' },
  ...(teams.data.value ?? []),
])
const buckets = computed(() => {
  const visible = props.workspaces.filter(workspace =>
    scope.value === 'all' || (workspace.teamId ?? 'personal') === scope.value,
  )
  const grouped = new Map<string, { name: string; spaces: WorkspaceResponse[] }>()
  for (const workspace of visible) {
    if (!workspace.groupId) continue
    const entry = grouped.get(workspace.groupId) ?? {
      name: workspace.teamName && scope.value === 'all'
        ? `${workspace.teamName} / ${workspace.groupName}`
        : workspace.groupName ?? '空间分组',
      spaces: [],
    }
    entry.spaces.push(workspace)
    grouped.set(workspace.groupId, entry)
  }
  const order = new Map((groups.data.value ?? []).map((group, index) => [group.id, index]))
  return [
    { id: 'ungrouped', name: '', spaces: visible.filter(workspace => !workspace.groupId) },
    ...Array.from(grouped.entries())
      .sort(([left], [right]) => (order.get(left) ?? Infinity) - (order.get(right) ?? Infinity) || left.localeCompare(right))
      .map(([id, group]) => ({ id, ...group })),
  ].filter(bucket => bucket.spaces.length)
})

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
      <div class="flex flex-wrap gap-1 px-1 pb-2" aria-label="空间范围">
        <button v-for="context in contexts" :key="context.id" type="button" class="wb-button rounded-full!"
          :class="{ 'wb-outlined': scope === context.id }" :aria-pressed="scope === context.id" @click="scope = context.id">
          {{ context.name }}
        </button>
      </div>
      <div class="max-h-64 overflow-y-auto">
        <template v-for="bucket in buckets" :key="bucket.id">
          <component :is="bucket.name ? 'details' : 'div'" :open="bucket.name ? true : undefined">
            <summary v-if="bucket.name" class="cursor-pointer px-2 py-1 text-xs text-[var(--text-muted)]">{{ bucket.name }}</summary>
            <button v-for="workspace in bucket.spaces" :key="workspace.id" type="button" class="wb-row w-full"
              @click="switchWorkspace(workspace.id)">
              <span class="min-w-0 flex-1 truncate text-left text-[var(--text-primary)]">{{ workspace.name }}</span>
              <span v-if="workspace.teamId" class="wb-badge capitalize">{{ workspace.myRole ?? 'Team' }}</span>
              <span v-else-if="workspace.issuePrefix" class="wb-badge font-mono">{{ workspace.issuePrefix }}</span>
              <Check v-if="workspace.id === activeWorkspace?.id" class="size-4 shrink-0 text-[var(--accent)]" aria-label="当前空间" />
            </button>
          </component>
        </template>
        <p v-if="!buckets.length" class="px-2 py-2 text-xs text-[var(--text-muted)]">当前范围暂无空间</p>
      </div>
      <div class="mt-1 border-t border-[var(--border-subtle)] pt-1">
        <button type="button" class="wb-row w-full" @click="showForm()">
          <Plus class="size-4 shrink-0" /> 新建空间
        </button>
        <RouterLink to="/settings/teams" class="wb-row" @click="menu?.hidePopover()">
          <Users class="size-4 shrink-0" /> 团队与空间分组管理
        </RouterLink>
      </div>
    </div>

    <CreateWorkspaceModal :open="createOpen" :default-team-id="scope" @close="createOpen = false" @created="handleCreated" />
  </div>
</template>
