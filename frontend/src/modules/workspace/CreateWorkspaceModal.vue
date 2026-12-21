<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { normalizeApiError } from '@/api/client'
import { useCreateWorkspaceMutation, useTeamsQuery, useWorkspaceGroupsQuery } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'

const props = defineProps<{ open: boolean; defaultTeamId?: string }>()
const emit = defineEmits<{
  close: []
  created: [workspace: WorkspaceResponse]
}>()

const create = useCreateWorkspaceMutation()
const name = ref('')
const prefix = ref('')
const problem = ref('')
const teamId = ref('')
const groupId = ref('')
const teams = useTeamsQuery()
const groups = useWorkspaceGroupsQuery()
const teamOptions = computed(() => (teams.data.value ?? []).filter(team => ['owner', 'admin'].includes(team.myRole)))
const groupOptions = computed(() => (groups.data.value ?? []).filter(group => (group.teamId ?? '') === teamId.value))
watch(teamId, () => { groupId.value = '' })
const busy = create.isPending

watch(() => props.open, (isOpen) => {
  if (isOpen) {
    teamId.value = teamOptions.value.some(team => team.id === props.defaultTeamId) ? props.defaultTeamId! : ''
    groupId.value = ''
    name.value = ''
    prefix.value = ''
    problem.value = ''
  }
})

async function submit() {
  if (busy.value || !props.open || !name.value.trim()) return
  problem.value = ''
  try {
    const workspace = await create.mutateAsync({
      name: name.value.trim(),
      teamId: teamId.value || undefined,
      groupId: groupId.value || undefined,
      issuePrefix: prefix.value.trim().toUpperCase() || undefined,
    })
    emit('created', workspace)
    emit('close')
  } catch (error) {
    problem.value = normalizeApiError(error).message
  }
}
</script>

<template>
  <BaseModal :open="open" :busy="busy" title="新建学习空间" @close="emit('close')">
    <form class="grid gap-3" @submit.prevent="submit">
      <label class="grid gap-1">
        空间名称
        <input v-model="name" autofocus class="wb-field" required maxlength="120" />
      </label>
      <label class="grid gap-1">
        任务编号前缀
        <input
          v-model="prefix"
          class="wb-field font-mono uppercase"
          pattern="[A-Za-z0-9]{2,12}"
          maxlength="12"
          placeholder="LOS"
        />
      </label>
      <label class="grid gap-1">空间归属
        <select v-model="teamId" class="wb-field">
          <option value="">个人空间</option>
          <option v-for="team in teamOptions" :key="team.id" :value="team.id">{{ team.name }}</option>
        </select>
      </label>
      <label class="grid gap-1">所属分组
        <select v-model="groupId" class="wb-field">
          <option value="">未分组</option>
          <option v-for="group in groupOptions" :key="group.id" :value="group.id">{{ group.name }}</option>
        </select>
      </label>
      <p v-if="problem" role="alert" class="wb-error">{{ problem }}</p>
      <button class="wb-button wb-primary justify-self-end" :disabled="busy || !name.trim()" type="submit">
        创建空间
      </button>
    </form>
  </BaseModal>
</template>
