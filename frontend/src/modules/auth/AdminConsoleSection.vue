<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Copy, Plus, ShieldAlert, Ticket, Trash2, UserCheck, UserX, Users } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  createAdminInvite,
  listAdminInvites,
  listAdminUsers,
  revokeAdminInvite,
  updateAdminUserStatus,
  type AdminUserView,
  type InviteView,
} from '@/api/ownerAuth'
import BaseModal from '@/components/BaseModal.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()

const invites = ref<InviteView[]>([])
const users = ref<AdminUserView[]>([])
const loading = ref(false)
const loadError = ref('')

const createModalOpen = ref(false)
const inviteMaxUses = ref<number>(1)
const inviteExpiryHours = ref<number | null>(168)
const inviteNote = ref('')
const createBusy = ref(false)
const createError = ref('')

const revokeInviteTarget = ref<InviteView | null>(null)
const toggleUserTarget = ref<AdminUserView | null>(null)
const actionBusy = ref(false)

const maxUseOptions = [1, 5, 10]
const expiryOptions: Array<{ label: string; value: number | null }> = [
  { label: '24 小时', value: 24 },
  { label: '7 天', value: 168 },
  { label: '30 天', value: 720 },
  { label: '永不过期', value: null },
]

function formatTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleString('zh-CN', { hour12: false })
}

function inviteStatusLabel(status: InviteView['status']): string {
  switch (status) {
    case 'active':
      return '可用'
    case 'exhausted':
      return '已用尽'
    case 'expired':
      return '已过期'
    case 'revoked':
      return '已作废'
  }
}

async function loadAll() {
  loading.value = true
  loadError.value = ''
  try {
    const [invList, userList] = await Promise.all([listAdminInvites(), listAdminUsers()])
    invites.value = invList
    users.value = userList
  } catch (err) {
    loadError.value = normalizeApiError(err).message
  } finally {
    loading.value = false
  }
}

function openCreateModal() {
  inviteMaxUses.value = 1
  inviteExpiryHours.value = 168
  inviteNote.value = ''
  createError.value = ''
  createModalOpen.value = true
}

async function submitCreateInvite() {
  if (createBusy.value) return
  createBusy.value = true
  createError.value = ''
  try {
    const created = await createAdminInvite({
      maxUses: inviteMaxUses.value,
      expiresInHours: inviteExpiryHours.value,
      note: inviteNote.value.trim() || null,
    })
    createModalOpen.value = false
    workbench.pushToast(`已生成邀请码 ${created.code}`, 'success')
    await loadAll()
  } catch (err) {
    createError.value = normalizeApiError(err).detail || normalizeApiError(err).message
  } finally {
    createBusy.value = false
  }
}

async function copyInviteCode(code: string) {
  try {
    await navigator.clipboard.writeText(code)
    workbench.pushToast(`已复制邀请码 ${code}`, 'success')
  } catch {
    workbench.pushToast('复制失败，请手动复制', 'error')
  }
}

async function confirmRevokeInvite() {
  if (!revokeInviteTarget.value || actionBusy.value) return
  actionBusy.value = true
  try {
    await revokeAdminInvite(revokeInviteTarget.value.id)
    revokeInviteTarget.value = null
    workbench.pushToast('邀请码已作废', 'success')
    await loadAll()
  } catch (err) {
    workbench.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    actionBusy.value = false
  }
}

async function confirmToggleUser() {
  if (!toggleUserTarget.value || actionBusy.value) return
  actionBusy.value = true
  const nextStatus = toggleUserTarget.value.status === 'active' ? 'disabled' : 'active'
  try {
    await updateAdminUserStatus(toggleUserTarget.value.id, { status: nextStatus })
    toggleUserTarget.value = null
    workbench.pushToast(nextStatus === 'disabled' ? '已停用账号并踢出其所有会话' : '已恢复启用该账号', 'success')
    await loadAll()
  } catch (err) {
    workbench.pushToast(normalizeApiError(err).detail || normalizeApiError(err).message, 'error')
  } finally {
    actionBusy.value = false
  }
}

onMounted(() => {
  void loadAll()
})
</script>

<template>
  <div class="grid gap-4">
    <p v-if="loadError" role="alert" class="wb-error">{{ loadError }}</p>

    <section class="los-setting-card">
      <header class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 class="flex items-center gap-2"><Ticket class="size-4" /> 邀请码管理</h2>
          <p class="los-muted text-xs">系统采用邀请制注册，仅持有效邀请码可创建新账号</p>
        </div>
        <button type="button" class="wb-button wb-primary" @click="openCreateModal">
          <Plus class="size-4" /> 生成邀请码
        </button>
      </header>

      <p v-if="loading && invites.length === 0" role="status" class="los-muted text-sm">正在加载邀请码…</p>
      <p v-else-if="invites.length === 0" class="los-muted text-sm">暂无邀请码，点击右上角生成。</p>

      <ul v-else class="grid gap-2.5">
        <li
          v-for="invite in invites"
          :key="invite.id"
          class="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-app)] p-3"
        >
          <div class="min-w-0">
            <div class="flex flex-wrap items-center gap-2">
              <code class="rounded border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-2 py-0.5 font-mono text-xs font-semibold tracking-wider text-[var(--text-primary)]">{{ invite.code }}</code>
              <span
                class="inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium"
                :style="invite.status === 'active'
                  ? {
                    borderColor: 'color-mix(in srgb, var(--status-green) 32%, transparent)',
                    background: 'color-mix(in srgb, var(--status-green) 14%, transparent)',
                    color: 'var(--status-green)',
                  }
                  : {
                    borderColor: 'var(--border-subtle)',
                    background: 'var(--bg-surface-active)',
                    color: 'var(--text-secondary)',
                  }"
              >
                {{ inviteStatusLabel(invite.status) }}
              </span>
              <span class="los-muted text-xs">剩余 {{ invite.remainingUses }}/{{ invite.maxUses }} 次</span>
            </div>
            <p class="los-muted mt-1 text-xs">
              <span v-if="invite.note">{{ invite.note }} · </span>
              过期时间: {{ invite.expiresAt ? formatTime(invite.expiresAt) : '永不过期' }}
            </p>
          </div>

          <div class="flex items-center gap-1.5">
            <button
              v-if="invite.status === 'active'"
              type="button"
              class="wb-button wb-outlined text-xs"
              @click="copyInviteCode(invite.code)"
            >
              <Copy class="size-3.5" /> 复制
            </button>
            <button
              v-if="invite.status === 'active'"
              type="button"
              class="wb-button wb-outlined text-xs"
              @click="revokeInviteTarget = invite"
            >
              <Trash2 class="size-3.5" /> 作废
            </button>
          </div>
        </li>
      </ul>
    </section>

    <section class="los-setting-card">
      <header class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 class="flex items-center gap-2"><Users class="size-4" /> 用户列表</h2>
          <p class="los-muted text-xs">停用账号将立即使该用户的 JWT、刷新会话及 MCP AI 令牌全部失效</p>
        </div>
      </header>

      <p v-if="loading && users.length === 0" role="status" class="los-muted text-sm">正在加载用户列表…</p>

      <ul v-else class="grid gap-2.5">
        <li
          v-for="u in users"
          :key="u.id"
          class="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-app)] p-3"
        >
          <div class="min-w-0">
            <div class="flex flex-wrap items-center gap-2">
              <span class="font-medium text-[var(--text-primary)]">{{ u.displayName }}</span>
              <span class="los-muted text-xs">{{ u.email }}</span>
              <span
                v-if="u.systemRole === 'admin'"
                class="inline-flex items-center rounded border border-[var(--border-strong)] bg-[var(--bg-surface-active)] px-1.5 py-0.5 font-mono text-[10.5px] font-medium text-[var(--text-primary)]"
              >
                Admin
              </span>
              <span
                class="inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium"
                :style="u.status === 'active'
                  ? {
                    borderColor: 'color-mix(in srgb, var(--status-green) 32%, transparent)',
                    background: 'color-mix(in srgb, var(--status-green) 14%, transparent)',
                    color: 'var(--status-green)',
                  }
                  : {
                    borderColor: 'color-mix(in srgb, var(--wb-error) 32%, transparent)',
                    background: 'color-mix(in srgb, var(--wb-error) 14%, transparent)',
                    color: 'var(--wb-error)',
                  }"
              >
                {{ u.status === 'active' ? '正常' : '已停用' }}
              </span>
            </div>
            <p class="los-muted mt-0.5 text-xs">
              注册: {{ formatTime(u.createdAt) }} · 最近登录: {{ formatTime(u.lastLoginAt) }}
            </p>
          </div>

          <button
            v-if="u.id !== session.user?.id"
            type="button"
            class="wb-button wb-outlined text-xs"
            @click="toggleUserTarget = u"
          >
            <component :is="u.status === 'active' ? UserX : UserCheck" class="size-3.5" />
            {{ u.status === 'active' ? '停用账号' : '恢复启用' }}
          </button>
        </li>
      </ul>
    </section>

    <BaseModal :open="createModalOpen" :busy="createBusy" title="生成邀请码" @close="createModalOpen = false">
      <form class="grid gap-3.5" @submit.prevent="submitCreateInvite">
        <div class="grid gap-1.5">
          <span class="text-sm text-[var(--text-secondary)]">可用次数</span>
          <div class="grid grid-cols-3 gap-2">
            <button
              v-for="count in maxUseOptions"
              :key="count"
              type="button"
              class="wb-button justify-center"
              :class="inviteMaxUses === count ? 'wb-primary' : 'wb-outlined'"
              @click="inviteMaxUses = count"
            >
              {{ count }} 次
            </button>
          </div>
        </div>

        <div class="grid gap-1.5">
          <span class="text-sm text-[var(--text-secondary)]">有效期</span>
          <div class="grid grid-cols-2 gap-2">
            <button
              v-for="opt in expiryOptions"
              :key="opt.label"
              type="button"
              class="wb-button justify-center"
              :class="inviteExpiryHours === opt.value ? 'wb-primary' : 'wb-outlined'"
              @click="inviteExpiryHours = opt.value"
            >
              {{ opt.label }}
            </button>
          </div>
        </div>

        <label class="los-field">
          备注（可选）
          <input v-model="inviteNote" class="wb-field" maxlength="200" placeholder="例如：给朋友测试 / 沙盒体验" />
        </label>

        <p v-if="createError" role="alert" class="wb-error">{{ createError }}</p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="createBusy" @click="createModalOpen = false">取消</button>
          <button type="submit" class="wb-button wb-primary" :disabled="createBusy">
            {{ createBusy ? '生成中…' : '立即生成' }}
          </button>
        </div>
      </form>
    </BaseModal>

    <BaseModal :open="Boolean(revokeInviteTarget)" :busy="actionBusy" title="作废邀请码" @close="revokeInviteTarget = null">
      <div class="grid gap-3">
        <p class="text-sm text-[var(--text-secondary)]">
          确定要作废邀请码 <code class="font-mono">{{ revokeInviteTarget?.code }}</code> 吗？作废后将无法用于注册新账号。
        </p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="actionBusy" @click="revokeInviteTarget = null">取消</button>
          <button type="button" class="wb-button wb-danger" :disabled="actionBusy" @click="confirmRevokeInvite">
            {{ actionBusy ? '处理中…' : '确认作废' }}
          </button>
        </div>
      </div>
    </BaseModal>

    <BaseModal
      :open="Boolean(toggleUserTarget)"
      :busy="actionBusy"
      :title="toggleUserTarget?.status === 'active' ? '停用用户账号' : '恢复启用用户账号'"
      @close="toggleUserTarget = null"
    >
      <div class="grid gap-3">
        <p class="flex items-start gap-2 text-sm text-[var(--text-secondary)]">
          <ShieldAlert class="mt-0.5 size-4 shrink-0 text-amber-400" />
          <span v-if="toggleUserTarget?.status === 'active'">
            确定要停用「{{ toggleUserTarget?.displayName }}」（{{ toggleUserTarget?.email }}）吗？该用户的现有 JWT、全部刷新会话和 MCP 令牌将立即失效。
          </span>
          <span v-else>
            确定要恢复启用「{{ toggleUserTarget?.displayName }}」（{{ toggleUserTarget?.email }}）吗？恢复后该用户可重新登录工作台。
          </span>
        </p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="actionBusy" @click="toggleUserTarget = null">取消</button>
          <button
            type="button"
            class="wb-button"
            :class="toggleUserTarget?.status === 'active' ? 'wb-danger' : 'wb-primary'"
            :disabled="actionBusy"
            @click="confirmToggleUser"
          >
            {{ actionBusy ? '处理中…' : (toggleUserTarget?.status === 'active' ? '确认停用' : '确认恢复') }}
          </button>
        </div>
      </div>
    </BaseModal>
  </div>
</template>
