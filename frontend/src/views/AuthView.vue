<script setup lang="ts">
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import OwnerUnlockGate from '@/modules/auth/OwnerUnlockGate.vue'
import { resolveSafeRedirect } from '@/router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { readDefaultHome } from '@/stores/workbench'

const route = useRoute()
const router = useRouter()
const session = useOwnerSessionStore()

const inviteCode = computed(() => {
  const raw = route.query.invite
  return typeof raw === 'string' ? raw.trim().toUpperCase() : ''
})

const initialMode = computed<'login' | 'register'>(() => {
  if (inviteCode.value) return 'register'
  return route.meta.authMode === 'register' || route.name === 'register' ? 'register' : 'login'
})

const targetAfterAuth = computed(() => resolveSafeRedirect(route.query.redirect) ?? readDefaultHome())

function navigateToTarget() {
  void router.replace(targetAfterAuth.value)
}

function handleModeChange(nextMode: 'login' | 'register') {
  const targetPath = nextMode === 'register' ? '/register' : '/login'
  if (route.path !== targetPath) {
    void router.replace({ path: targetPath, query: route.query })
  }
}

watch(
  () => session.phase,
  (phase) => {
    if (phase === 'unlocked') {
      navigateToTarget()
    }
  },
  { immediate: true },
)
</script>

<template>
  <OwnerUnlockGate
    :initial-mode="initialMode"
    :initial-invite-code="inviteCode"
    @authenticated="navigateToTarget"
    @mode-change="handleModeChange"
  />
</template>
