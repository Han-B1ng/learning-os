<script setup lang="ts">
import { useQueryClient } from '@tanstack/vue-query'
import { onMounted, watch } from 'vue'
import { RouterView } from 'vue-router'
import { watchUnauthorizedRequests } from '@/api/client'
import OwnerUnlockGate from '@/modules/auth/OwnerUnlockGate.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const session = useOwnerSessionStore()
const queryClient = useQueryClient()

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
</template>
