<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { computed, reactive, ref, watch } from 'vue'
import {
  addTeamMember, createTeam, createWorkspaceGroup, removeTeamMember, removeWorkspaceGroup,
  updateTeam, updateTeamMember, updateWorkspaceGroup,
} from '@/api/collaboration'
import { normalizeApiError } from '@/api/client'
import {
  queryKeys, useTeamMembersQuery, useTeamsQuery, useUpdateWorkspaceMutation,
  useWorkspaceGroupsQuery, useWorkspacesQuery,
} from '@/api/queries'
import type { AddTeamMemberRequest, WorkspaceGroupResponse, WorkspaceMemberResponse, WorkspaceResponse } from '@/api/types'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const client = useQueryClient()
const session = useOwnerSessionStore()
const teams = useTeamsQuery()
const groups = useWorkspaceGroupsQuery()
const workspaces = useWorkspacesQuery()
const updateWorkspace = useUpdateWorkspaceMutation()
const scope = ref('')
const team = computed(() => teams.data.value?.find((item) => item.id === scope.value))
const members = useTeamMembersQuery(() => team.value?.id ?? null)
const scopeAdmin = computed(() => !scope.value || team.value?.myRole === 'owner' || team.value?.myRole === 'admin')
const scopedGroups = computed(() => (groups.data.value ?? []).filter((group) => (group.teamId ?? '') === scope.value))
const scopedSpaces = computed(() => (workspaces.data.value ?? []).filter((space) => (space.teamId ?? '') === scope.value))
const personalSpaces = computed(() => (workspaces.data.value ?? []).filter((space) => !space.teamId))

const teamDraft = reactive({ name: '', slug: '', description: '', icon: '' })
const creatingTeam = ref(false)
const email = ref('')
const role = ref<AddTeamMemberRequest['role']>('member')
const groupName = ref('')
const groupEditing = ref<string>()
const groupDraft = reactive({ name: '', sort: 0 })
const movingSpace = ref('')
const busy = ref(false)
const error = ref('')
const loadError = computed(() => teams.error.value ?? groups.error.value ?? members.error.value ?? workspaces.error.value)

watch([scope, team], () => {
  teamDraft.name = team.value?.name ?? ''
  teamDraft.slug = team.value?.slug ?? ''
  teamDraft.description = team.value?.description ?? ''
  teamDraft.icon = team.value?.icon ?? ''
  creatingTeam.value = false
  groupEditing.value = undefined
  movingSpace.value = ''
})
watch(teams.data, (list) => {
  if (list && scope.value && !list.some((item) => item.id === scope.value)) scope.value = ''
})

async function run(action: () => Promise<unknown>) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    await action()
    await Promise.all([
      client.invalidateQueries({ queryKey: ['teams'] }),
      client.invalidateQueries({ queryKey: ['workspace-groups'] }),
      client.invalidateQueries({ queryKey: queryKeys.workspaces, exact: true }),
      client.invalidateQueries({ predicate: ({ queryKey }) => queryKey[0] === 'workspaces' && queryKey[2] === 'members' }),
    ])
  } catch (cause) {
    error.value = normalizeApiError(cause).message
  } finally {
    busy.value = false
  }
}

function startTeam() {
  Object.assign(teamDraft, { name: '', slug: '', description: '', icon: '' })
  creatingTeam.value = true
}

function saveTeam() {
  const name = teamDraft.name.trim()
  if (!name) return
  const payload = { name, description: teamDraft.description.trim(), icon: teamDraft.icon.trim() }
  const id = team.value?.id
  void run(async () => {
    if (creatingTeam.value) {
      const created = await createTeam({ ...payload, slug: teamDraft.slug.trim() || undefined })
      client.setQueryData(['teams'], (previous: typeof teams.data.value) => [...(previous ?? []), created])
      scope.value = created.id
    } else if (id) {
      await updateTeam(id, payload)
    }
  })
}

function invite(id: string) {
  void run(async () => {
    await addTeamMember(id, { email: email.value.trim(), role: role.value })
    email.value = ''
  })
}

function changeRole(teamId: string, member: WorkspaceMemberResponse, event: Event) {
  const select = event.target as HTMLSelectElement
  const selected = select.value as AddTeamMemberRequest['role']
  select.value = member.role
  void run(() => updateTeamMember(teamId, member.userId, { role: selected }))
}

function addGroup() {
  const name = groupName.value.trim()
  if (!name) return
  void run(async () => {
    await createWorkspaceGroup({ name, teamId: scope.value || undefined })
    groupName.value = ''
  })
}

function editGroup(group: WorkspaceGroupResponse) {
  groupEditing.value = group.id
  Object.assign(groupDraft, { name: group.name, sort: group.sort })
}

function saveGroup(id: string) {
  void run(async () => {
    await updateWorkspaceGroup(id, { name: groupDraft.name.trim(), sort: groupDraft.sort })
    groupEditing.value = undefined
  })
}

function assignGroup(space: WorkspaceResponse, event: Event) {
  const select = event.target as HTMLSelectElement
  const groupId = select.value
  select.value = space.groupId ?? ''
  void run(() => updateWorkspace.mutateAsync({
    workspaceId: space.id,
    payload: { version: space.version, groupId: groupId || undefined, clearGroup: !groupId },
  }))
}

function moveSpace() {
  const space = personalSpaces.value.find((item) => item.id === movingSpace.value)
  const teamId = team.value?.id
  if (!space || !teamId) return
  void run(async () => {
    await updateWorkspace.mutateAsync({
      workspaceId: space.id, payload: { version: space.version, teamId },
    })
    movingSpace.value = ''
  })
}
</script>

<template>
  <div class="grid gap-5" :aria-busy="busy">
    <div class="flex flex-wrap items-end gap-2">
      <label class="grid gap-1">
        管理范围
        <select v-model="scope" class="wb-field" :disabled="busy" @change="creatingTeam = false">
          <option value="">个人空间</option>
          <option v-for="item in teams.data.value ?? []" :key="item.id" :value="item.id">{{ item.name }}</option>
        </select>
      </label>
      <button type="button" class="wb-button wb-outlined" :disabled="busy" @click="startTeam">新建团队</button>
    </div>
    <p v-if="error || loadError" class="wb-error" role="alert">{{ error || normalizeApiError(loadError).message }}</p>

    <section v-if="creatingTeam || team" class="los-setting-card grid gap-3">
      <div class="flex flex-wrap items-center justify-between gap-2">
        <h3 class="font-semibold">{{ creatingTeam ? '新建团队' : team?.name }}</h3>
        <span v-if="team && !creatingTeam" class="wb-badge">{{ team.myRole }} · {{ team.memberCount }} 位成员 · {{ team.workspaceCount }} 个空间</span>
      </div>
      <form v-if="creatingTeam || scopeAdmin" class="grid gap-3" @submit.prevent="saveTeam">
        <label class="grid gap-1">团队名称<input v-model="teamDraft.name" class="wb-field" required maxlength="120" /></label>
        <label v-if="creatingTeam" class="grid gap-1">
          团队标识
          <input v-model="teamDraft.slug" class="wb-field" maxlength="64" pattern="[A-Za-z0-9]+(?:[-][A-Za-z0-9]+)*" placeholder="留空时自动生成" />
        </label>
        <label class="grid gap-1">简介<textarea v-model="teamDraft.description" class="wb-field" rows="2" /></label>
        <label class="grid gap-1">图标标识<input v-model="teamDraft.icon" class="wb-field" maxlength="64" /></label>
        <div class="flex gap-2">
          <button class="wb-button wb-primary" :disabled="busy">{{ creatingTeam ? '创建团队' : '保存团队' }}</button>
          <button v-if="creatingTeam" type="button" class="wb-button" @click="creatingTeam = false; scope = ''">取消</button>
        </div>
      </form>
      <p v-else-if="team?.description">{{ team.description }}</p>
    </section>

    <section v-if="team && !creatingTeam" class="los-setting-card grid gap-3">
      <h3 class="font-semibold">团队成员</h3>
      <form v-if="scopeAdmin" class="flex flex-wrap items-end gap-2" @submit.prevent="invite(team.id)">
        <label class="grid flex-1 gap-1">已注册用户邮箱
          <input v-model="email" type="email" class="wb-field" maxlength="320" required />
        </label>
        <label class="grid gap-1">角色
          <select v-model="role" class="wb-field">
            <option value="admin">Admin</option><option value="member">Member</option><option value="viewer">Viewer</option>
          </select>
        </label>
        <button class="wb-button wb-primary" :disabled="busy">添加成员</button>
      </form>
      <p v-if="members.isLoading.value">正在加载成员…</p>
      <ul class="grid gap-1 divide-y divide-[var(--border-subtle)]">
        <li v-for="member in members.data.value ?? []" :key="member.userId" class="flex flex-wrap items-center gap-2 py-2">
          <div class="min-w-0 flex-1">
            <p class="truncate">{{ member.displayName }}</p>
            <p class="truncate text-xs text-[var(--text-muted)]">{{ member.email }}</p>
          </div>
          <select v-if="scopeAdmin && member.role !== 'owner'" :value="member.role" class="wb-field"
            :aria-label="`${member.displayName} 的角色`" :disabled="busy"
            @change="changeRole(team.id, member, $event)">
            <option value="admin">Admin</option><option value="member">Member</option><option value="viewer">Viewer</option>
          </select>
          <span v-else class="wb-badge">{{ member.role }}</span>
          <button v-if="member.role !== 'owner' && (scopeAdmin || session.user?.id === member.userId)"
            type="button" class="wb-button wb-error" :disabled="busy"
            @click="run(() => removeTeamMember(team!.id, member.userId))">
            {{ session.user?.id === member.userId ? '退出团队' : '移除' }}
          </button>
        </li>
      </ul>
    </section>

    <section v-if="!creatingTeam" class="los-setting-card grid gap-3">
      <h3 class="font-semibold">空间分组</h3>
      <form v-if="scopeAdmin" class="flex flex-wrap items-end gap-2" @submit.prevent="addGroup">
        <label class="grid flex-1 gap-1">新分组名称<input v-model="groupName" class="wb-field" maxlength="100" required /></label>
        <button class="wb-button wb-primary" :disabled="busy">添加分组</button>
      </form>
      <p v-if="!scopedGroups.length" class="text-sm text-[var(--text-muted)]">当前范围暂无分组。</p>
      <ul class="grid gap-1 divide-y divide-[var(--border-subtle)]">
        <li v-for="group in scopedGroups" :key="group.id" class="py-2">
          <form v-if="groupEditing === group.id" class="flex flex-wrap items-end gap-2" @submit.prevent="saveGroup(group.id)">
            <label class="grid gap-1">名称<input v-model="groupDraft.name" class="wb-field" maxlength="100" required /></label>
            <label class="grid gap-1">排序<input v-model.number="groupDraft.sort" class="wb-field w-20" type="number" required /></label>
            <button class="wb-button wb-primary" :disabled="busy">保存</button>
            <button type="button" class="wb-button" @click="groupEditing = undefined">取消</button>
          </form>
          <div v-else class="flex flex-wrap items-center gap-2">
            <span class="flex-1">{{ group.name }}</span>
            <button v-if="scopeAdmin" type="button" class="wb-button" :disabled="busy" @click="editGroup(group)">编辑</button>
            <button v-if="scopeAdmin" type="button" class="wb-button wb-error" :disabled="busy" @click="run(() => removeWorkspaceGroup(group.id))">删除分组</button>
          </div>
        </li>
      </ul>
      <div v-for="space in scopedSpaces" :key="space.id" class="flex items-center justify-between gap-2">
        <span class="min-w-0 truncate">{{ space.name }}</span>
        <select class="wb-field" :value="space.groupId ?? ''" :aria-label="`${space.name}的分组`"
          :disabled="busy || !scopeAdmin" @change="assignGroup(space, $event)">
          <option value="">未分组</option>
          <option v-for="group in scopedGroups" :key="group.id" :value="group.id">{{ group.name }}</option>
        </select>
      </div>
      <form v-if="team && scopeAdmin && personalSpaces.length" class="flex flex-wrap items-end gap-2" @submit.prevent="moveSpace">
        <label class="grid gap-1">移入个人空间
          <select v-model="movingSpace" class="wb-field" required>
            <option value="">选择要与团队共享的空间</option>
            <option v-for="space in personalSpaces" :key="space.id" :value="space.id">{{ space.name }}</option>
          </select>
        </label>
        <button class="wb-button wb-outlined" :disabled="busy || !movingSpace">移入团队</button>
      </form>
    </section>
  </div>
</template>
