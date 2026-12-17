import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import {
  broadcastAuthLogout,
  normalizeApiError,
  runCoordinatedRefresh,
  subscribeAuthBroadcast,
} from '@/api/client'
import {
  fetchBootstrap,
  loginWithPassword,
  logoutOwnerSession,
  registerWithInvite,
  type BootstrapResponse,
  type CurrentUser,
} from '@/api/ownerAuth'
import {
  clearBootstrapSnapshot,
  readBootstrapSnapshot,
  saveBootstrapSnapshot,
} from './bootstrapSnapshot'

type SessionPhase = 'checking' | 'locked' | 'unlocked' | 'unavailable'

export const useOwnerSessionStore = defineStore('ownerSession', () => {
  const cachedSnapshot = readBootstrapSnapshot()
  const hasCachedSession = cachedSnapshot?.session?.authenticated === true

  const phase = ref<SessionPhase>(hasCachedSession ? 'unlocked' : 'checking')
  const authRequired = ref(cachedSnapshot?.session?.authRequired ?? false)
  const registrationMode = ref<string>(cachedSnapshot?.session?.registrationMode ?? 'invite_only')
  const currentSessionId = ref<string | null>(cachedSnapshot?.session?.currentSessionId ?? null)
  const user = ref<CurrentUser | null>(cachedSnapshot?.session?.user ?? null)
  const bootstrapPayload = ref<BootstrapResponse | null>(hasCachedSession ? cachedSnapshot : null)
  const optimisticHydrated = ref(hasCachedSession)
  const unlocking = ref(false)
  const locking = ref(false)
  const unlockError = ref('')
  const lockError = ref('')
  const retryAfterSeconds = ref(0)
  const userInitiatedLogout = ref(false)

  let retryTimer: ReturnType<typeof setInterval> | null = null

  function resetLocalSession(targetPhase: 'locked' | 'unavailable' = 'locked', errorMessage = '') {
    clearBootstrapSnapshot()
    user.value = null
    currentSessionId.value = null
    bootstrapPayload.value = null
    optimisticHydrated.value = false
    unlockError.value = errorMessage
    phase.value = targetPhase
  }

  subscribeAuthBroadcast({
    onLogout: () => {
      userInitiatedLogout.value = true
      resetLocalSession('locked')
    },
  })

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

  async function readBootstrap(preferredWorkspaceId?: string | null) {
    const payload = await fetchBootstrap(preferredWorkspaceId)
    const session = payload.session
    authRequired.value = session.authRequired
    registrationMode.value = session.registrationMode ?? 'invite_only'
    currentSessionId.value = session.currentSessionId ?? null
    user.value = session.user ?? null
    optimisticHydrated.value = false
    if (session.authenticated === true) {
      bootstrapPayload.value = payload
      phase.value = 'unlocked'
      saveBootstrapSnapshot(payload)
    } else {
      bootstrapPayload.value = null
      phase.value = 'locked'
      clearBootstrapSnapshot()
    }
    return payload
  }

  async function checkSession(preferredWorkspaceId?: string | null) {
    const wasOptimisticallyUnlocked = phase.value === 'unlocked' && optimisticHydrated.value
    if (!wasOptimisticallyUnlocked) {
      phase.value = 'checking'
    }
    try {
      const payload = await readBootstrap(preferredWorkspaceId)
      if (!payload.session.authenticated && payload.session.authRequired && !userInitiatedLogout.value) {
        const refreshed = await runCoordinatedRefresh()
        if (refreshed) {
          await readBootstrap(preferredWorkspaceId)
        }
      }
    } catch {
      resetLocalSession('unavailable')
    }
  }

  function expireSession() {
    resetLocalSession('locked', '会话已失效，请重新登录。')
  }

  function setUserProfile(updated: CurrentUser) {
    user.value = updated
    if (bootstrapPayload.value?.session) {
      const nextPayload: BootstrapResponse = {
        ...bootstrapPayload.value,
        session: {
          ...bootstrapPayload.value.session,
          user: updated,
        },
      }
      bootstrapPayload.value = nextPayload
      saveBootstrapSnapshot(nextPayload)
    }
  }

  async function login(email: string, password: string, preferredWorkspaceId?: string | null) {
    if ((phase.value !== 'locked' && phase.value !== 'checking') || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    startCooldown(0)
    try {
      userInitiatedLogout.value = false
      await loginWithPassword({ email: email.trim(), password })
      await readBootstrap(preferredWorkspaceId)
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

  async function register(
    email: string,
    displayName: string,
    password: string,
    inviteCode: string,
    preferredWorkspaceId?: string | null,
  ) {
    if ((phase.value !== 'locked' && phase.value !== 'checking') || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    startCooldown(0)
    try {
      userInitiatedLogout.value = false
      await registerWithInvite({
        email: email.trim(),
        displayName: displayName.trim(),
        password,
        inviteCode: inviteCode.trim().toUpperCase(),
      })
      await readBootstrap(preferredWorkspaceId)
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

  async function lock() {
    if (phase.value !== 'unlocked' || !authRequired.value || locking.value) return
    await logout()
  }

  async function logout() {
    if (phase.value !== 'unlocked' || locking.value) return
    locking.value = true
    lockError.value = ''
    clearBootstrapSnapshot()
    try {
      await logoutOwnerSession()
      userInitiatedLogout.value = true
      resetLocalSession('locked')
      broadcastAuthLogout()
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
    bootstrapPayload,
    optimisticHydrated,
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
    lock,
    logout,
  }
})
