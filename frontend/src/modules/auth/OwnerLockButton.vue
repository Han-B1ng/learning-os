<script setup lang="ts">
import { LockKeyhole } from 'lucide-vue-next'
import { useOwnerSessionStore } from '@/stores/ownerSession'

defineProps<{ variant?: 'sidebar' }>()
const session = useOwnerSessionStore()
</script>

<template>
  <div v-if="session.authRequired">
    <button
      :class="variant === 'sidebar' ? 'wb-row w-full' : 'wb-button'"
      type="button"
      :disabled="session.locking"
      @click="session.lock()"
    >
      <LockKeyhole class="size-4 shrink-0" aria-hidden="true" />
      {{ session.locking ? '正在锁定…' : '锁定工作台' }}
    </button>
    <p v-if="session.lockError" class="wb-error mt-1 text-xs" role="alert">{{ session.lockError }}</p>
  </div>
</template>
