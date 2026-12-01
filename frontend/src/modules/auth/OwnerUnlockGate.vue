<script setup lang="ts">
import { nextTick, ref, useTemplateRef } from 'vue'
import { LockKeyhole } from 'lucide-vue-next'
import { useOwnerSessionStore } from '@/stores/ownerSession'

const session = useOwnerSessionStore()
const passcode = ref('')
const passcodeInput = useTemplateRef<HTMLInputElement>('passcode-input')

async function submit() {
  if (!passcode.value || session.unlocking) return
  await session.unlock(passcode.value)
  passcode.value = ''
  await nextTick()
  passcodeInput.value?.focus()
}
</script>

<template>
  <main class="owner-gate" aria-labelledby="owner-gate-title">
    <section class="owner-card">
      <div class="owner-icon" aria-hidden="true"><LockKeyhole :size="18" /></div>
      <h1 id="owner-gate-title">Learning OS</h1>

      <p v-if="session.phase === 'checking'" role="status">正在检查会话…</p>
      <template v-else-if="session.phase === 'unavailable'">
        <p role="alert">暂时无法检查会话。</p>
        <button class="wb-button" type="button" @click="session.checkSession()">重试</button>
      </template>
      <form v-else class="owner-form" method="post" @submit.prevent="submit">
        <label for="owner-passcode">工作台口令</label>
        <input
          id="owner-passcode"
          ref="passcode-input"
          v-model="passcode"
          class="wb-field"
          name="password"
          type="password"
          autocomplete="current-password"
          :aria-describedby="session.unlockError ? 'owner-unlock-error' : undefined"
          :readonly="session.unlocking"
          required
          autofocus
        />
        <p v-if="session.unlockError" id="owner-unlock-error" class="wb-error" role="alert">
          {{ session.unlockError }}
        </p>
        <button class="wb-button owner-submit" type="submit" :disabled="session.unlocking">
          {{ session.unlocking ? '正在解锁…' : '解锁工作台' }}
        </button>
      </form>
    </section>
  </main>
</template>

<style scoped>
.owner-gate {
  color-scheme: dark;
  --bg-app: var(--bg-app-dark);
  --bg-surface: var(--bg-surface-dark);
  --bg-surface-hover: var(--bg-surface-hover-dark);
  --border-subtle: var(--border-subtle-dark);
  --border-strong: var(--border-strong-dark);
  --text-primary: var(--text-primary-dark);
  --text-secondary: var(--text-secondary-dark);
  --text-muted: var(--text-muted-dark);
  --accent: var(--accent-dark);
  display: grid;
  place-items: center;
  min-height: 100%;
  padding: 1.25rem;
  background: var(--bg-app);
  color: var(--text-primary);
}

.owner-card {
  width: min(100%, 23rem);
  display: grid;
  gap: 1rem;
  padding: clamp(1.25rem, 5vw, 1.75rem);
  border: 1px solid var(--border-subtle);
  border-radius: 12px;
  background: var(--bg-surface);
}

.owner-icon {
  display: grid;
  place-items: center;
  width: 2.25rem;
  height: 2.25rem;
  border: 1px solid var(--border-strong);
  border-radius: 8px;
  color: var(--accent);
}

.owner-card h1 {
  font-size: 1.25rem;
  font-weight: 650;
  letter-spacing: -0.025em;
}

.owner-card p,
.owner-card label {
  font-size: 0.875rem;
  color: var(--text-secondary);
}

.owner-form {
  display: grid;
  gap: 0.625rem;
}

.owner-form input,
.owner-submit {
  min-height: 2.5rem;
}

.owner-card .owner-submit {
  justify-content: center;
  margin-top: 0.25rem;
  color: var(--bg-app);
  background: var(--accent);
  font-weight: 650;
}

.owner-card .owner-submit:hover:not(:disabled) {
  background: var(--text-primary);
}
</style>
