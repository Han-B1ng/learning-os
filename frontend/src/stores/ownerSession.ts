import { defineStore } from 'pinia'
import { ref } from 'vue'
import { normalizeApiError } from '@/api/client'
import { fetchOwnerSession, logoutOwnerSession, unlockOwnerSession } from '@/api/ownerAuth'

type SessionPhase = 'checking' | 'locked' | 'unlocked' | 'unavailable'

export const useOwnerSessionStore = defineStore('ownerSession', () => {
  const phase = ref<SessionPhase>('checking')
  const authRequired = ref(false)
  const unlocking = ref(false)
  const locking = ref(false)
  const unlockError = ref('')
  const lockError = ref('')

  async function readSession() {
    const session = await fetchOwnerSession()
    authRequired.value = session.authRequired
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
    unlockError.value = '会话已失效，请重新解锁。'
    phase.value = 'locked'
  }

  async function unlock(passcode: string) {
    if (phase.value !== 'locked' || unlocking.value) return
    unlocking.value = true
    unlockError.value = ''
    try {
      await unlockOwnerSession(passcode)
      await readSession()
      if (phase.value === 'locked') {
        unlockError.value = '浏览器未能建立会话，请确认已允许此站点保存 Cookie。'
      }
    } catch (error) {
      const { status } = normalizeApiError(error)
      unlockError.value = status === 429
        ? '尝试次数过多，请稍后再试。'
        : status === 401
          ? '解锁口令不正确。'
          : '暂时无法解锁，请稍后重试。'
    } finally {
      unlocking.value = false
    }
  }

  async function lock() {
    if (phase.value !== 'unlocked' || !authRequired.value || locking.value) return
    locking.value = true
    lockError.value = ''
    try {
      await logoutOwnerSession()
      unlockError.value = ''
      phase.value = 'locked'
    } catch {
      lockError.value = '暂时无法锁定工作台，请重试。'
    } finally {
      locking.value = false
    }
  }

  return { phase, authRequired, unlocking, locking, unlockError, lockError, checkSession, expireSession, unlock, lock }
})
