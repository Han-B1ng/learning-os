<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { X } from 'lucide-vue-next'
import { onMounted, watch } from 'vue'
import { RouterView } from 'vue-router'
import { watchUnauthorizedRequests } from '@/api/client'
import OwnerUnlockGate from '@/modules/auth/OwnerUnlockGate.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()
const queryClient = useQueryClient()

workbench.initThemeSync()

watch(() => session.phase, (phase, previous, onCleanup) => {
  if (phase === 'unlocked') {
    onCleanup(watchUnauthorizedRequests(session.expireSession))
  } else if (previous === 'unlocked') {
    queryClient.clear()
  }
}, { flush: 'sync' })

onMounted(session.checkSession)
</script>

<template>
  <RouterView v-if="session.phase === 'unlocked'" />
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
