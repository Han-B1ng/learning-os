import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { normalizeApiError } from '@/api/client'
import {
  fetchOwnerSession,
  loginWithPassword,
  logoutOwnerSession,
  registerWithInvite,
  unlockOwnerSession,
  type CurrentUser,
} from '@/api/ownerAuth'

type SessionPhase = 'checking' | 'locked' | 'unlocked' | 'unavailable'

export const useOwnerSessionStore = defineStore('ownerSession', () => {
  const phase = ref<SessionPhase>('checking')
  const authRequired = ref(false)
  const registrationMode = ref<string>('invite_only')
  const currentSessionId = ref<string | null>(null)
  const user = ref<CurrentUser | null>(null)
  const unlocking = ref(false)
  const locking = ref(false)
  const unlockError = ref('')
  const lockError = ref('')
  const retryAfterSeconds = ref(0)

  let retryTimer: ReturnType<typeof setInterval> | null = null

  const isAdmin = computed(() => user.value?.systemRole === 'admin')

  function startCooldown(seconds?: number) {
    if (retryTimer) {
      clearInterval(retryTimer)
      retryTimer = null
    }
    if (!seconds || seconds <= 0) {
      retryAfterSeconds.value = 0
      return
    }
    retryAfterSeconds.value = seconds
    retryTimer = setInterval(() => {
      if (retryAfterSeconds.value <= 1) {
        retryAfterSeconds.value = 0
        if (retryTimer) {
          clearInterval(retryTimer)
          retryTimer = null
        }
      } else {
        retryAfterSeconds.value -= 1
      }
    }, 1000)
  }

  async function readSession() {
    const session = await fetchOwnerSession()
    authRequired.value = session.authRequired
    registrationMode.value = session.registrationMode ?? 'invite_only'
    currentSessionId.value = session.currentSessionId ?? null
    user.value = session.user ?? null
    phase.value = session.authenticated === true ? 'unlocked' : 'locked'
  }

  async function checkSession() {
    phase.value = 'checking'
    try {
      await readSession()
    } catch {
      phase.value = 'unavailable'
    }
  }

  function expireSession() {
    user.value = null
    currentSessionId.value = null
    unlockError.value = '会话已失效，请重新登录。'
    phase.value = 'locked'
  }

  function setUserProfile(updated: CurrentUser) {
    user.value = updated
  }

  async function login(email: string, password: string) {
    if (phase.value !== 'locked' || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    startCooldown(0)
    try {
      await loginWithPassword({ email: email.trim(), password })
      await readSession()
      if (phase.value === 'locked') {
        unlockError.value = '浏览器未能建立会话，请确认已允许此站点保存 Cookie。'
      }
    } catch (error) {
      const normalized = normalizeApiError(error)
      if (normalized.status === 429) {
        startCooldown(normalized.retryAfterSeconds ?? 60)
        unlockError.value = '登录尝试次数过多，请等待冷却后再试。'
      } else if (normalized.status === 403) {
        unlockError.value = '该账号已被管理员停用，请联系管理员。'
      } else if (normalized.status === 401) {
        unlockError.value = '邮箱或密码不正确。'
      } else {
        unlockError.value = normalized.message || '暂时无法登录，请稍后重试。'
      }
    } finally {
      unlocking.value = false
    }
  }

  async function register(email: string, displayName: string, password: string, inviteCode: string) {
    if (phase.value !== 'locked' || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    startCooldown(0)
    try {
      await registerWithInvite({
        email: email.trim(),
        displayName: displayName.trim(),
        password,
        inviteCode: inviteCode.trim().toUpperCase(),
      })
      await readSession()
      if (phase.value === 'locked') {
        unlockError.value = '注册成功但浏览器未能建立会话，请确认已允许 Cookie。'
      }
    } catch (error) {
      const normalized = normalizeApiError(error)
      if (normalized.status === 409) {
        unlockError.value = '该邮箱已注册，请直接登录。'
      } else if (normalized.status === 400) {
        unlockError.value = normalized.detail || '邀请码无效、已过期或已用尽，请核对后重试。'
      } else if (normalized.status === 429) {
        startCooldown(normalized.retryAfterSeconds ?? 60)
        unlockError.value = '操作过于频繁，请稍后再试。'
      } else {
        unlockError.value = normalized.message || '注册失败，请稍后重试。'
      }
    } finally {
      unlocking.value = false
    }
  }

  async function unlock(passcode: string) {
    if (phase.value !== 'locked' || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    startCooldown(0)
    try {
      await unlockOwnerSession(passcode)
      await readSession()
      if (phase.value === 'locked') {
        unlockError.value = '浏览器未能建立会话，请确认已允许此站点保存 Cookie。'
      }
    } catch (error) {
      const normalized = normalizeApiError(error)
      if (normalized.status === 429) {
        startCooldown(normalized.retryAfterSeconds ?? 60)
        unlockError.value = '尝试次数过多，请稍后再试。'
      } else if (normalized.status === 401) {
        unlockError.value = '解锁口令不正确。'
      } else {
        unlockError.value = '暂时无法解锁，请稍后重试。'
      }
    } finally {
      unlocking.value = false
    }
  }

  async function lock() {
    if (phase.value !== 'unlocked' || !authRequired.value || locking.value) return
    await logout()
  }

  async function logout() {
    if (phase.value !== 'unlocked' || locking.value) return
    locking.value = true
    lockError.value = ''
    try {
      await logoutOwnerSession()
      user.value = null
      currentSessionId.value = null
      unlockError.value = ''
      phase.value = 'locked'
    } catch {
      lockError.value = '暂时无法退出登录，请重试。'
    } finally {
      locking.value = false
    }
  }

  return {
    phase,
    authRequired,
    registrationMode,
    currentSessionId,
    user,
    isAdmin,
    unlocking,
    locking,
    unlockError,
    lockError,
    retryAfterSeconds,
    checkSession,
    expireSession,
    setUserProfile,
    login,
    register,
    unlock,
    lock,
    logout,
  }
})
