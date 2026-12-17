<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useTemplateRef, watch } from 'vue'
import {
  ArrowLeft,
  BookOpen,
  CheckCircle2,
  Cpu,
  Eye,
  EyeOff,
  FolderTree,
  KeyRound,
  Layers,
  Moon,
  Sparkles,
  Sun,
  Ticket,
  UserPlus,
} from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { useWorkbenchStore } from '@/stores/workbench'

type AuthMode = 'login' | 'register'

const props = withDefaults(
  defineProps<{
    initialMode?: AuthMode
    initialInviteCode?: string
    showNavLinks?: boolean
  }>(),
  {
    initialMode: 'login',
    initialInviteCode: '',
    showNavLinks: true,
  },
)

const emit = defineEmits<{
  authenticated: []
  modeChange: [mode: AuthMode]
}>()

const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()

const normalizedInitialInvite = computed(() => props.initialInviteCode.trim().toUpperCase())
const mode = ref<AuthMode>(normalizedInitialInvite.value ? 'register' : props.initialMode)

const email = ref('')
const password = ref('')
const showPassword = ref(false)
const displayName = ref('')
const inviteCode = ref(normalizedInitialInvite.value)
const localError = ref('')

const emailInput = useTemplateRef<HTMLInputElement>('email-input')

const isDark = computed(() => {
  if (workbench.theme === 'dark') return true
  if (workbench.theme === 'light') return false
  return typeof window !== 'undefined' && window.matchMedia?.('(prefers-color-scheme: dark)').matches
})

function toggleTheme() {
  workbench.setTheme(isDark.value ? 'light' : 'dark')
}

watch(
  () => [props.initialMode, normalizedInitialInvite.value] as const,
  ([nextMode, nextInvite]) => {
    if (nextInvite) {
      inviteCode.value = nextInvite
      mode.value = 'register'
      void nextTick(() => emailInput.value?.focus())
    } else if (nextMode && !email.value && !password.value) {
      mode.value = nextMode
    }
  },
)

onMounted(() => {
  if (normalizedInitialInvite.value) {
    void nextTick(() => emailInput.value?.focus())
  }
})

const hasPrefilledInvite = computed(
  () => Boolean(normalizedInitialInvite.value && inviteCode.value.trim().toUpperCase() === normalizedInitialInvite.value),
)

const passwordLengthStatus = computed(() => {
  const len = password.value.length
  if (len === 0) return { state: 'idle', text: '密码长度需为 8–128 位字符' }
  if (len < 8) return { state: 'short', text: `还差 ${8 - len} 位（当前 ${len}/8）` }
  if (len > 128) return { state: 'invalid', text: `超出 128 位上限（当前 ${len} 位）` }
  return { state: 'valid', text: `密码长度符合要求（${len} 位）` }
})

const activeError = computed(() => localError.value || session.unlockError)
const isCoolingDown = computed(() => session.retryAfterSeconds > 0)

function handleInviteInput(event: Event) {
  const target = event.target as HTMLInputElement
  const cleaned = target.value.trim().toUpperCase()
  inviteCode.value = cleaned
  if (target.value !== cleaned) {
    target.value = cleaned
  }
}

function handleInvitePaste(event: ClipboardEvent) {
  const pasted = event.clipboardData?.getData('text')
  if (!pasted) return
  event.preventDefault()
  inviteCode.value = pasted.trim().toUpperCase()
}

function switchMode(next: AuthMode) {
  if (mode.value === next || session.unlocking) return
  mode.value = next
  localError.value = ''
  session.unlockError = ''
  password.value = ''
  showPassword.value = false
  emit('modeChange', next)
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
    await session.login(email.value, password.value, workbench.activeWorkspaceId)
    if (session.phase === 'unlocked') {
      emit('authenticated')
    } else if (session.phase === 'locked') {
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
  const normalizedInvite = inviteCode.value.trim().toUpperCase()
  inviteCode.value = normalizedInvite
  if (!normalizedInvite) {
    localError.value = '请输入管理员提供的邀请码（如 LOS-XXXX-XXXX-XXXX）。'
    return
  }

  await session.register(
    email.value,
    displayName.value,
    password.value,
    normalizedInvite,
    workbench.activeWorkspaceId,
  )
  if (session.phase === 'unlocked') {
    emit('authenticated')
  } else if (session.phase === 'locked') {
    password.value = ''
  }
}

const valuePoints = [
  {
    icon: FolderTree,
    title: '知识树 + 五色进度聚合',
    desc: '把碎片想法沉淀到长期学科骨架，进度与费曼复述分离管理。',
  },
  {
    icon: Sparkles,
    title: '0ms 秒开与全链路加速',
    desc: '本地乐观水合 + 并发冷启动，打开页面即可进入心流状态。',
  },
  {
    icon: Cpu,
    title: '原生 MCP & 实时 SSE 同步',
    desc: '一键接入 Claude Code / Cursor，AI 写入工作台毫秒级刷新。',
  },
]
</script>

<template>
  <div class="auth-shell">
    <header v-if="showNavLinks" class="auth-topbar">
      <div class="auth-topbar-inner">
        <RouterLink class="auth-brand" to="/welcome">
          <span class="auth-brand-mark" aria-hidden="true">
            <Layers class="size-4" />
          </span>
          <span>Learning OS</span>
        </RouterLink>

        <div class="flex items-center gap-2">
          <RouterLink to="/docs" class="auth-nav-link">
            <BookOpen class="size-3.5" /> 开发者文档
          </RouterLink>
          <button
            type="button"
            class="auth-icon-btn"
            :aria-label="isDark ? '切换为浅色主题' : '切换为深色主题'"
            :title="isDark ? '切换为浅色主题' : '切换为深色主题'"
            @click="toggleTheme"
          >
            <Sun v-if="isDark" class="size-4" />
            <Moon v-else class="size-4" />
          </button>
        </div>
      </div>
    </header>

    <main class="auth-main" aria-labelledby="owner-gate-title">
      <div class="auth-grid">
        <!-- LEFT BRAND & INVITE PANEL -->
        <aside class="auth-showcase">
          <div v-if="normalizedInitialInvite" class="auth-invite-banner" role="status">
            <div class="auth-invite-banner-head">
              <Ticket class="size-4 text-[var(--status-green)]" aria-hidden="true" />
              <span>受邀加入 Learning OS · 邀请码已自动就绪</span>
            </div>
            <p class="auth-invite-code-pill">{{ normalizedInitialInvite }}</p>
            <p class="text-xs leading-relaxed text-[var(--text-secondary)]">
              邀请码已为你自动填入右侧表单，只需填写邮箱、昵称并设置密码即可立即初始化专属学习空间。
            </p>
          </div>

          <div class="auth-showcase-copy">
            <span class="auth-mode-badge">
              {{ mode === 'register' ? '受邀注册 · 初始化专属空间' : '欢迎回来 · 进入个人工作台' }}
            </span>
            <h1 id="owner-gate-title">
              {{ mode === 'register' ? '开启你的长期学习操作系统' : '继续你的深度学习心流' }}
            </h1>
            <p class="auth-showcase-desc">
              {{
                mode === 'register'
                  ? '注册完成后将自动创建你的个人学习空间与默认工作流，随时可在 Web、桌面端与 AI Agent 间无缝同步。'
                  : '使用注册邮箱与密码登录工作台，所有知识树、学习周期与费曼复述记录即刻就绪。'
              }}
            </p>
          </div>

          <ul class="auth-points">
            <li v-for="point in valuePoints" :key="point.title" class="auth-point">
              <span class="auth-point-icon" aria-hidden="true">
                <component :is="point.icon" class="size-4" />
              </span>
              <div>
                <h2>{{ point.title }}</h2>
                <p>{{ point.desc }}</p>
              </div>
            </li>
          </ul>
        </aside>

        <!-- RIGHT AUTH CARD -->
        <section class="owner-card">
          <template v-if="session.phase === 'unavailable'">
            <div class="grid gap-3 py-4 text-center">
              <p role="alert" class="text-sm text-[var(--text-secondary)]">暂时无法连接到服务，请检查网络后重试。</p>
              <button
                class="wb-button wb-primary justify-self-center"
                type="button"
                @click="session.checkSession(workbench.activeWorkspaceId)"
              >
                重新连接
              </button>
            </div>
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
                <KeyRound :size="14" /> 账号登录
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
                <span>个人昵称</span>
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

              <div class="auth-field">
                <label for="auth-password">
                  {{ mode === 'login' ? '密码' : '设置密码（8–128 位）' }}
                </label>
                <div class="auth-password-wrap">
                  <input
                    id="auth-password"
                    v-model="password"
                    class="wb-field auth-password-input"
                    name="password"
                    :type="showPassword ? 'text' : 'password'"
                    :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
                    placeholder="••••••••"
                    :readonly="session.unlocking"
                    required
                  />
                  <button
                    type="button"
                    class="auth-eye-btn"
                    :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                    :aria-pressed="showPassword"
                    @click="showPassword = !showPassword"
                  >
                    <EyeOff v-if="showPassword" :size="16" />
                    <Eye v-else :size="16" />
                  </button>
                </div>
                <p
                  v-if="mode === 'register'"
                  class="auth-password-hint"
                  :class="`is-${passwordLengthStatus.state}`"
                >
                  {{ passwordLengthStatus.text }}
                </p>
              </div>

              <div v-if="mode === 'register'" class="auth-field">
                <div class="flex items-center justify-between gap-2">
                  <label for="auth-invite-code">邀请码</label>
                  <span v-if="hasPrefilledInvite" class="auth-invite-ready-pill">
                    <CheckCircle2 :size="12" /> 已自动预填
                  </span>
                </div>
                <input
                  id="auth-invite-code"
                  :value="inviteCode"
                  class="wb-field font-mono uppercase"
                  name="inviteCode"
                  type="text"
                  autocomplete="off"
                  placeholder="LOS-XXXX-XXXX-XXXX"
                  maxlength="40"
                  :readonly="session.unlocking"
                  required
                  @input="handleInviteInput"
                  @paste="handleInvitePaste"
                />
              </div>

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

          <footer v-if="showNavLinks" class="owner-footer">
            <RouterLink class="owner-footer-link" to="/welcome">
              <ArrowLeft :size="13" /> 返回产品介绍
            </RouterLink>
            <RouterLink class="owner-footer-link" to="/docs">
              <BookOpen :size="13" /> 开发者文档
            </RouterLink>
          </footer>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.auth-shell {
  min-height: 100%;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(ellipse 75% 45% at 50% -10%, color-mix(in srgb, var(--accent) 13%, transparent), transparent 70%),
    var(--bg-app);
  color: var(--text-primary);
}

.auth-topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  border-bottom: 1px solid var(--border-subtle);
  background: color-mix(in srgb, var(--bg-app) 84%, transparent);
  backdrop-filter: blur(12px);
}

.auth-topbar-inner {
  width: min(1040px, calc(100% - 2rem));
  margin-inline: auto;
  min-height: 3.5rem;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.auth-brand {
  display: inline-flex;
  align-items: center;
  gap: 0.5rem;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
  text-decoration: none;
}

.auth-brand-mark {
  display: grid;
  place-items: center;
  width: 1.8rem;
  height: 1.8rem;
  border-radius: 8px;
  border: 1px solid var(--border-strong);
  background: var(--bg-surface);
  color: var(--accent);
}

.auth-nav-link {
  display: inline-flex;
  align-items: center;
  gap: 0.35rem;
  padding: 0.38rem 0.68rem;
  border-radius: 8px;
  font-size: 0.82rem;
  color: var(--text-secondary);
  text-decoration: none;
}

.auth-nav-link:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.auth-icon-btn {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-secondary);
  cursor: pointer;
}

.auth-icon-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}

.auth-main {
  flex: 1;
  display: grid;
  place-items: center;
  padding: clamp(1.5rem, 4vw, 3rem) 1rem;
}

.auth-grid {
  width: min(980px, 100%);
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  gap: clamp(1.5rem, 4vw, 3.25rem);
  align-items: center;
}

.auth-showcase {
  display: grid;
  gap: 1.4rem;
}

.auth-invite-banner {
  display: grid;
  gap: 0.45rem;
  padding: 0.95rem 1.05rem;
  border-radius: 12px;
  border: 1px solid color-mix(in srgb, var(--status-green) 40%, var(--border-subtle));
  background: color-mix(in srgb, var(--status-green) 8%, var(--bg-surface));
}

.auth-invite-banner-head {
  display: flex;
  align-items: center;
  gap: 0.45rem;
  font-size: 0.82rem;
  font-weight: 640;
  color: var(--text-primary);
}

.auth-invite-code-pill {
  justify-self: start;
  padding: 0.16rem 0.55rem;
  border-radius: 6px;
  border: 1px solid color-mix(in srgb, var(--status-green) 35%, transparent);
  background: var(--bg-surface);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 0.78rem;
  font-weight: 650;
  color: var(--status-green);
}

.auth-mode-badge {
  display: inline-flex;
  padding: 0.22rem 0.65rem;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  font-size: 0.74rem;
  font-weight: 560;
  color: var(--accent);
}

.auth-showcase-copy h1 {
  margin-top: 0.85rem;
  font-size: clamp(1.65rem, 3vw, 2.2rem);
  line-height: 1.2;
  font-weight: 700;
  letter-spacing: -0.03em;
}

.auth-showcase-desc {
  margin-top: 0.65rem;
  font-size: 0.89rem;
  line-height: 1.65;
  color: var(--text-secondary);
}

.auth-points {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 0.85rem;
}

.auth-point {
  display: flex;
  align-items: flex-start;
  gap: 0.75rem;
}

.auth-point-icon {
  display: grid;
  place-items: center;
  width: 2rem;
  height: 2rem;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--accent);
  flex-shrink: 0;
}

.auth-point h2 {
  font-size: 0.86rem;
  font-weight: 620;
  color: var(--text-primary);
}

.auth-point p {
  margin-top: 0.15rem;
  font-size: 0.79rem;
  line-height: 1.55;
  color: var(--text-muted);
}

.owner-card {
  width: 100%;
  display: grid;
  gap: 1.15rem;
  padding: clamp(1.35rem, 4vw, 1.85rem);
  border: 1px solid var(--border-subtle);
  border-radius: 16px;
  background: var(--bg-surface);
  box-shadow: 0 22px 55px rgba(0, 0, 0, 0.14);
}

.auth-mode-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0.35rem;
  padding: 0.25rem;
  border: 1px solid var(--border-subtle);
  border-radius: 9px;
  background: var(--bg-surface-subtle);
}

.auth-mode-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 0.35rem;
  padding: 0.48rem 0.6rem;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-secondary);
  font-size: 0.8125rem;
  font-weight: 560;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease;
}

.auth-mode-tab.is-active {
  background: var(--bg-surface);
  color: var(--text-primary);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.08);
}

.owner-form {
  display: grid;
  gap: 0.85rem;
}

.auth-field {
  display: grid;
  gap: 0.32rem;
  font-size: 0.8125rem;
  color: var(--text-secondary);
}

.owner-form input,
.owner-submit {
  min-height: 2.5rem;
}

.auth-password-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.auth-password-input {
  width: 100%;
  padding-right: 2.5rem;
}

.auth-eye-btn {
  position: absolute;
  right: 0.45rem;
  display: grid;
  place-items: center;
  width: 1.9rem;
  height: 1.9rem;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
}

.auth-eye-btn:hover {
  background: var(--bg-surface-hover);
  color: var(--text-primary);
}

.auth-password-hint {
  font-size: 0.73rem;
  color: var(--text-muted);
}

.auth-password-hint.is-valid {
  color: var(--status-green);
}

.auth-password-hint.is-short,
.auth-password-hint.is-invalid {
  color: var(--status-yellow);
}

.auth-invite-ready-pill {
  display: inline-flex;
  align-items: center;
  gap: 0.25rem;
  padding: 0.08rem 0.45rem;
  border-radius: 999px;
  background: color-mix(in srgb, var(--status-green) 14%, transparent);
  color: var(--status-green);
  font-size: 0.7rem;
  font-weight: 600;
}

.owner-card .owner-submit {
  justify-content: center;
  margin-top: 0.25rem;
  color: #ffffff;
  background: var(--accent-button);
  border-color: transparent;
  font-weight: 600;
}

.owner-card .owner-submit:hover:not(:disabled) {
  filter: brightness(1.08);
}

.owner-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem;
  padding-top: 0.8rem;
  border-top: 1px solid var(--border-subtle);
}

.owner-footer-link {
  display: inline-flex;
  align-items: center;
  gap: 0.3rem;
  font-size: 0.78rem;
  color: var(--text-muted);
  text-decoration: none;
  transition: color 0.15s ease;
}

.owner-footer-link:hover {
  color: var(--text-primary);
}

@media (max-width: 860px) {
  .auth-grid {
    grid-template-columns: minmax(0, 1fr);
    max-width: 28rem;
  }
  .auth-points {
    display: none;
  }
}
</style>
