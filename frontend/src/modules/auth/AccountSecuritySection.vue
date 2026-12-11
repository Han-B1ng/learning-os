<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { KeyRound, Laptop, LogOut, ShieldCheck, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  changeAuthPassword,
  listActiveSessions,
  revokeActiveSession,
  revokeOtherSessions,
  updateAuthProfile,
  type ActiveSessionView,
} from '@/api/ownerAuth'
import BaseModal from '@/components/BaseModal.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()

const displayName = ref(session.user?.displayName ?? '')
const profileBusy = ref(false)
const profileError = ref('')

const passwordModalOpen = ref(false)
const currentPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const passwordBusy = ref(false)
const passwordError = ref('')

const sessions = ref<ActiveSessionView[]>([])
const sessionsLoading = ref(false)
const sessionsError = ref('')

const revokeTarget = ref<ActiveSessionView | null>(null)
const revokeOthersOpen = ref(false)
const revokeBusy = ref(false)

const otherSessionsCount = computed(() => sessions.value.filter(s => !s.current).length)

function formatTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return date.toLocaleString('zh-CN', { hour12: false })
}

async function loadSessions() {
  sessionsLoading.value = true
  sessionsError.value = ''
  try {
    sessions.value = await listActiveSessions()
  } catch (err) {
    sessionsError.value = normalizeApiError(err).message
  } finally {
    sessionsLoading.value = false
  }
}

async function saveProfile() {
  const trimmed = displayName.value.trim()
  if (!trimmed || profileBusy.value || trimmed === session.user?.displayName) return
  profileBusy.value = true
  profileError.value = ''
  try {
    const updated = await updateAuthProfile({ displayName: trimmed })
    session.setUserProfile(updated)
    workbench.pushToast('个人昵称已更新', 'success')
  } catch (err) {
    profileError.value = normalizeApiError(err).message
  } finally {
    profileBusy.value = false
  }
}

function openPasswordModal() {
  currentPassword.value = ''
  newPassword.value = ''
  confirmPassword.value = ''
  passwordError.value = ''
  passwordModalOpen.value = true
}

async function submitPasswordChange() {
  if (passwordBusy.value) return
  passwordError.value = ''
  if (newPassword.value.length < 8 || newPassword.value.length > 128) {
    passwordError.value = '新密码长度需在 8 到 128 个字符之间。'
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    passwordError.value = '两次输入的新密码不一致。'
    return
  }
  passwordBusy.value = true
  try {
    await changeAuthPassword({
      currentPassword: currentPassword.value,
      newPassword: newPassword.value,
    })
    passwordModalOpen.value = false
    workbench.pushToast('密码已更新，其他设备会话已自动下线', 'success')
    await loadSessions()
  } catch (err) {
    passwordError.value = normalizeApiError(err).detail || normalizeApiError(err).message
  } finally {
    passwordBusy.value = false
  }
}

async function confirmRevokeSingle() {
  if (!revokeTarget.value || revokeBusy.value) return
  revokeBusy.value = true
  try {
    await revokeActiveSession(revokeTarget.value.id)
    revokeTarget.value = null
    workbench.pushToast('已将该设备踢下线', 'success')
    await loadSessions()
  } catch (err) {
    workbench.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    revokeBusy.value = false
  }
}

async function confirmRevokeOthers() {
  if (revokeBusy.value) return
  revokeBusy.value = true
  try {
    const res = await revokeOtherSessions()
    revokeOthersOpen.value = false
    workbench.pushToast(`已退出 ${res.revokedCount} 台其他设备`, 'success')
    await loadSessions()
  } catch (err) {
    workbench.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    revokeBusy.value = false
  }
}

onMounted(() => {
  displayName.value = session.user?.displayName ?? ''
  void loadSessions()
})
</script>

<template>
  <div class="grid gap-4">
    <section class="los-setting-card">
      <header class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2>个人资料</h2>
          <p class="los-muted text-xs">
            {{ session.user?.email ?? '未登录' }}
            <span
              v-if="session.isAdmin"
              class="ml-1.5 inline-flex items-center rounded bg-[var(--accent)]/15 px-1.5 py-0.5 text-[11px] font-medium text-[var(--accent)]"
            >
              Admin
            </span>
          </p>
        </div>
        <button type="button" class="wb-button wb-outlined" @click="openPasswordModal">
          <KeyRound class="size-4" /> 修改密码
        </button>
      </header>

      <form class="grid gap-3" @submit.prevent="saveProfile">
        <label class="los-field">
          个人昵称
          <input v-model="displayName" class="wb-field" required maxlength="80" />
        </label>
        <p v-if="profileError" role="alert" class="wb-error">{{ profileError }}</p>
        <button
          type="submit"
          class="wb-button wb-primary justify-self-end"
          :disabled="profileBusy || !displayName.trim() || displayName.trim() === session.user?.displayName"
        >
          {{ profileBusy ? '保存中…' : '保存昵称' }}
        </button>
      </form>
    </section>

    <section class="los-setting-card">
      <header class="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 class="flex items-center gap-2"><ShieldCheck class="size-4" /> 活跃登录设备</h2>
          <p class="los-muted text-xs">管理当前账号在各浏览器与桌面端的有效刷新会话</p>
        </div>
        <button
          v-if="otherSessionsCount > 0"
          type="button"
          class="wb-button wb-outlined"
          @click="revokeOthersOpen = true"
        >
          <LogOut class="size-4" /> 退出所有其他设备
        </button>
      </header>

      <p v-if="sessionsLoading && sessions.length === 0" role="status" class="los-muted text-sm">正在加载登录设备…</p>
      <p v-else-if="sessionsError" role="alert" class="wb-error">{{ sessionsError }}</p>
      <p v-else-if="sessions.length === 0" class="los-muted text-sm">当前暂无持久化的活跃刷新会话（如本地免登录开发态）。</p>

      <ul v-else class="grid gap-2.5">
        <li
          v-for="item in sessions"
          :key="item.id"
          class="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-app)] p-3"
        >
          <div class="flex min-w-0 items-start gap-2.5">
            <Laptop class="mt-0.5 size-4 shrink-0 text-[var(--text-secondary)]" />
            <div class="min-w-0">
              <div class="flex flex-wrap items-center gap-2">
                <span class="truncate font-medium text-[var(--text-primary)]">{{ item.deviceLabel || '未知设备' }}</span>
                <span
                  v-if="item.current"
                  class="inline-flex items-center rounded-full bg-emerald-500/15 px-2 py-0.5 text-[11px] font-medium text-emerald-400"
                >
                  当前设备
                </span>
              </div>
              <p class="los-muted mt-0.5 text-xs">
                IP: {{ item.ipSummary || '未知' }} · 最近活跃: {{ formatTime(item.lastActiveAt) }}
              </p>
            </div>
          </div>

          <button
            v-if="!item.current"
            type="button"
            class="wb-button wb-outlined text-xs"
            @click="revokeTarget = item"
          >
            <Trash2 class="size-3.5" /> 踢下线
          </button>
        </li>
      </ul>
    </section>

    <BaseModal :open="passwordModalOpen" :busy="passwordBusy" title="修改账号密码" @close="passwordModalOpen = false">
      <form class="grid gap-3" @submit.prevent="submitPasswordChange">
        <label class="los-field">
          当前密码
          <input v-model="currentPassword" type="password" class="wb-field" autocomplete="current-password" required autofocus />
        </label>
        <label class="los-field">
          新密码（8-128 位）
          <input v-model="newPassword" type="password" class="wb-field" autocomplete="new-password" minlength="8" maxlength="128" required />
        </label>
        <label class="los-field">
          确认新密码
          <input v-model="confirmPassword" type="password" class="wb-field" autocomplete="new-password" minlength="8" maxlength="128" required />
        </label>
        <p class="los-muted text-xs">修改密码后，除当前设备外的所有其他登录设备都将立即失效。</p>
        <p v-if="passwordError" role="alert" class="wb-error">{{ passwordError }}</p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="passwordBusy" @click="passwordModalOpen = false">取消</button>
          <button type="submit" class="wb-button wb-primary" :disabled="passwordBusy">
            {{ passwordBusy ? '提交中…' : '确认修改' }}
          </button>
        </div>
      </form>
    </BaseModal>

    <BaseModal :open="Boolean(revokeTarget)" :busy="revokeBusy" title="确认踢下线该设备" @close="revokeTarget = null">
      <div class="grid gap-3">
        <p class="text-sm text-[var(--text-secondary)]">
          确定要吊销「{{ revokeTarget?.deviceLabel || '未知设备' }}」（IP: {{ revokeTarget?.ipSummary || '未知' }}）的刷新会话吗？该设备将需要重新登录。
        </p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="revokeBusy" @click="revokeTarget = null">取消</button>
          <button type="button" class="wb-button wb-danger" :disabled="revokeBusy" @click="confirmRevokeSingle">
            {{ revokeBusy ? '处理中…' : '确认踢下线' }}
          </button>
        </div>
      </div>
    </BaseModal>

    <BaseModal :open="revokeOthersOpen" :busy="revokeBusy" title="退出所有其他设备" @close="revokeOthersOpen = false">
      <div class="grid gap-3">
        <p class="text-sm text-[var(--text-secondary)]">
          确定要立即退出除当前设备外的全部 {{ otherSessionsCount }} 台设备吗？
        </p>
        <div class="flex justify-end gap-2">
          <button type="button" class="wb-button wb-outlined" :disabled="revokeBusy" @click="revokeOthersOpen = false">取消</button>
          <button type="button" class="wb-button wb-danger" :disabled="revokeBusy" @click="confirmRevokeOthers">
            {{ revokeBusy ? '处理中…' : '全部退出' }}
          </button>
        </div>
      </div>
    </BaseModal>
  </div>
</template>
