<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { X } from 'lucide-vue-next'
import { computed, onMounted, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import { watchUnauthorizedRequests } from '@/api/client'
import { hydrateBootstrapCache } from '@/api/queries'
import OwnerUnlockGate from '@/modules/auth/OwnerUnlockGate.vue'
import { scheduleWorkbenchIdlePrefetch } from '@/router/routeLoaders'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { readDefaultHome, useWorkbenchStore } from '@/stores/workbench'
import WelcomeView from '@/views/WelcomeView.vue'

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()
const queryClient = useQueryClient()
const route = useRoute()
const router = useRouter()

workbench.initThemeSync()

const isPublicRoute = computed(() => Boolean(route.meta.public))
const showGuestLanding = computed(
  () =>
    !isPublicRoute.value &&
    route.path === '/' &&
    (session.phase === 'locked' || session.phase === 'checking'),
)

watch(
  () => session.bootstrapPayload,
  (payload) => {
    if (!payload) return
    hydrateBootstrapCache(queryClient, payload)
    if (payload.activeWorkspaceId && payload.activeWorkspaceId !== workbench.activeWorkspaceId) {
      workbench.setActiveWorkspaceId(payload.activeWorkspaceId)
    }
  },
  { immediate: true, flush: 'sync' },
)

watch(
  () => session.phase,
  (phase, previous, onCleanup) => {
    if (phase === 'unlocked') {
      onCleanup(watchUnauthorizedRequests(session.expireSession))
      scheduleWorkbenchIdlePrefetch()
      if (route.path === '/') {
        const home = readDefaultHome()
        if (home !== '/') {
          void router.replace(home)
        }
      }
    } else if (previous === 'unlocked') {
      queryClient.clear()
    }
  },
  { immediate: true, flush: 'sync' },
)

onMounted(() => {
  void session.checkSession(workbench.activeWorkspaceId)
})
</script>

<template>
  <RouterView v-if="isPublicRoute || session.phase === 'unlocked'" />
  <WelcomeView v-else-if="showGuestLanding" />
  <OwnerUnlockGate v-else />

  <div class="wb-toasts" aria-live="polite">
    <div v-for="toast in workbench.toasts" :key="toast.id" class="wb-toast" :class="{ 'wb-error': toast.kind === 'error' }">
      <span>{{ toast.message }}</span>
      <button type="button" class="wb-icon" aria-label="关闭通知" @click="workbench.dismissToast(toast.id)">
        <X class="size-4" />
      </button>
    </div>
  </div>
</template>
