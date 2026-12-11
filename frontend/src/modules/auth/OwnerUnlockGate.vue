<script setup lang="ts">
import { computed, nextTick, ref, useTemplateRef } from 'vue'
import { KeyRound, LockKeyhole, UserPlus } from 'lucide-vue-next'
import { useOwnerSessionStore } from '@/stores/ownerSession'

type AuthMode = 'login' | 'register'

const session = useOwnerSessionStore()
const mode = ref<AuthMode>('login')

const email = ref('')
const password = ref('')
const displayName = ref('')
const inviteCode = ref('')
const localError = ref('')

const emailInput = useTemplateRef<HTMLInputElement>('email-input')

const activeError = computed(() => localError.value || session.unlockError)
const isCoolingDown = computed(() => session.retryAfterSeconds > 0)

function switchMode(next: AuthMode) {
  if (mode.value === next || session.unlocking) return
  mode.value = next
  localError.value = ''
  session.unlockError = ''
  password.value = ''
  void nextTick(() => emailInput.value?.focus())
}

async function submit() {
  if (session.unlocking || isCoolingDown.value) return
  localError.value = ''

  if (!email.value.trim()) {
    localError.value = '请输入邮箱地址。'
    return
  }

  if (mode.value === 'login') {
    if (!password.value) {
      localError.value = '请输入密码。'
      return
    }
    await session.login(email.value, password.value)
    if (session.phase === 'locked') {
      password.value = ''
    }
    return
  }

  if (!displayName.value.trim()) {
    localError.value = '请输入个人昵称。'
    return
  }
  if (password.value.length < 8 || password.value.length > 128) {
    localError.value = '密码长度需在 8 到 128 个字符之间。'
    return
  }
  if (!inviteCode.value.trim()) {
    localError.value = '请输入管理员提供的邀请码（如 LOS-XXXX-XXXX-XXXX）。'
    return
  }

  await session.register(email.value, displayName.value, password.value, inviteCode.value)
  if (session.phase === 'locked') {
    password.value = ''
  }
}
</script>

<template>
  <main class="owner-gate" aria-labelledby="owner-gate-title">
    <section class="owner-card">
      <div class="owner-header">
        <div class="owner-icon" aria-hidden="true"><LockKeyhole :size="18" /></div>
        <div>
          <h1 id="owner-gate-title">Learning OS</h1>
          <p class="owner-subtitle">个人长期学习知识与任务工作台</p>
        </div>
      </div>

      <p v-if="session.phase === 'checking'" role="status">正在检查会话…</p>
      <template v-else-if="session.phase === 'unavailable'">
        <p role="alert">暂时无法检查会话。</p>
        <button class="wb-button" type="button" @click="session.checkSession()">重试</button>
      </template>
      <template v-else>
        <div class="auth-mode-tabs" role="tablist" aria-label="认证方式">
          <button
            type="button"
            role="tab"
            class="auth-mode-tab"
            :class="{ 'is-active': mode === 'login' }"
            :aria-selected="mode === 'login'"
            @click="switchMode('login')"
          >
            <KeyRound :size="14" /> 账号密码登录
          </button>
          <button
            type="button"
            role="tab"
            class="auth-mode-tab"
            :class="{ 'is-active': mode === 'register' }"
            :aria-selected="mode === 'register'"
            @click="switchMode('register')"
          >
            <UserPlus :size="14" /> 凭邀请码注册
          </button>
        </div>

        <form class="owner-form" method="post" @submit.prevent="submit">
          <label class="auth-field" for="auth-email">
            <span>邮箱</span>
            <input
              id="auth-email"
              ref="email-input"
              v-model="email"
              class="wb-field"
              name="email"
              type="email"
              autocomplete="email"
              placeholder="name@example.com"
              :readonly="session.unlocking"
              required
              autofocus
            />
          </label>

          <label v-if="mode === 'register'" class="auth-field" for="auth-display-name">
            <span>昵称</span>
            <input
              id="auth-display-name"
              v-model="displayName"
              class="wb-field"
              name="name"
              type="text"
              autocomplete="name"
              placeholder="你的称呼"
              maxlength="80"
              :readonly="session.unlocking"
              required
            />
          </label>

          <label class="auth-field" for="auth-password">
            <span>{{ mode === 'login' ? '密码' : '设置密码（8-128 位）' }}</span>
            <input
              id="auth-password"
              v-model="password"
              class="wb-field"
              name="password"
              type="password"
              :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
              placeholder="••••••••"
              :readonly="session.unlocking"
              required
            />
          </label>

          <label v-if="mode === 'register'" class="auth-field" for="auth-invite-code">
            <span>邀请码</span>
            <input
              id="auth-invite-code"
              v-model="inviteCode"
              class="wb-field font-mono uppercase"
              name="inviteCode"
              type="text"
              autocomplete="off"
              placeholder="LOS-XXXX-XXXX-XXXX"
              maxlength="40"
              :readonly="session.unlocking"
              required
            />
          </label>

          <p v-if="activeError" id="owner-unlock-error" class="wb-error" role="alert">
            {{ activeError }}
            <span v-if="isCoolingDown">（请等待 {{ session.retryAfterSeconds }} 秒后重试）</span>
          </p>

          <button
            class="wb-button owner-submit"
            type="submit"
            :disabled="session.unlocking || isCoolingDown"
          >
            <template v-if="session.unlocking">
              {{ mode === 'login' ? '正在登录…' : '正在创建账号…' }}
            </template>
            <template v-else-if="isCoolingDown">
              冷却中 ({{ session.retryAfterSeconds }}s)
            </template>
            <template v-else>
              {{ mode === 'login' ? '登录工作台' : '注册并进入工作台' }}
            </template>
          </button>
        </form>
      </template>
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
  width: min(100%, 25rem);
  display: grid;
  gap: 1.125rem;
  padding: clamp(1.35rem, 5vw, 1.85rem);
  border: 1px solid var(--border-subtle);
  border-radius: 14px;
  background: var(--bg-surface);
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.35);
}

.owner-header {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}

.owner-icon {
  display: grid;
  place-items: center;
  width: 2.35rem;
  height: 2.35rem;
  border: 1px solid var(--border-strong);
  border-radius: 9px;
  color: var(--accent);
  flex-shrink: 0;
}

.owner-card h1 {
  font-size: 1.2rem;
  font-weight: 650;
  letter-spacing: -0.025em;
  line-height: 1.2;
}

.owner-subtitle {
  margin-top: 0.15rem;
  font-size: 0.8rem;
  color: var(--text-muted);
}

.auth-mode-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0.35rem;
  padding: 0.25rem;
  border: 1px solid var(--border-subtle);
  border-radius: 9px;
  background: var(--bg-app);
}

.auth-mode-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.35rem;
  padding: 0.45rem 0.6rem;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.8125rem;
  font-weight: 550;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.auth-mode-tab.is-active {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.owner-form {
  display: grid;
  gap: 0.75rem;
}

.auth-field {
  display: grid;
  gap: 0.3rem;
  font-size: 0.8125rem;
  color: var(--text-secondary);
}

.owner-form input,
.owner-submit {
  min-height: 2.45rem;
}

.owner-card .owner-submit {
  justify-content: center;
  margin-top: 0.35rem;
  color: var(--bg-app);
  background: var(--accent);
  font-weight: 650;
}

.owner-card .owner-submit:hover:not(:disabled) {
  background: var(--text-primary);
}
</style>
