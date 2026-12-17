<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useTemplateRef, watch } from 'vue'
import {
  ArrowLeft,
  ArrowRight,
  BookOpen,
  CheckCircle2,
  Cpu,
  Eye,
  EyeOff,
  FolderTree,
  KeyRound,
  Lock,
  Mail,
  Sparkles,
  Ticket,
  User,
  UserPlus,
} from 'lucide-vue-next'
import { RouterLink } from 'vue-router'
import '@/modules/portal/portal.css'
import PortalFooter from '@/modules/portal/components/PortalFooter.vue'
import PortalTopBar from '@/modules/portal/components/PortalTopBar.vue'
import StatusBadge from '@/modules/portal/components/StatusBadge.vue'
import { useMotionBudget } from '@/modules/portal/composables/useMotionBudget'
import { usePortalTheme } from '@/modules/portal/composables/usePortalTheme'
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

const root = ref<HTMLElement>()
const session = useOwnerSessionStore()
const workbench = useWorkbenchStore()
const { portalTheme } = usePortalTheme()
const motionIdle = useMotionBudget(root)

const normalizedInitialInvite = computed(() => props.initialInviteCode.trim().toUpperCase())
const mode = ref<AuthMode>(normalizedInitialInvite.value ? 'register' : props.initialMode)

const email = ref('')
const password = ref('')
const showPassword = ref(false)
const displayName = ref('')
const inviteCode = ref(normalizedInitialInvite.value)
const localError = ref('')

const emailInput = useTemplateRef<HTMLInputElement>('email-input')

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
    title: '0ms 秒开与并发冷启动',
    desc: '本地乐观水合 + 后端并发查库，打开页面即刻进入心流状态。',
  },
  {
    icon: Cpu,
    title: '原生 MCP & 实时 SSE 同步',
    desc: '一键接入 Claude Code / Cursor，AI 写入工作台毫秒级刷新。',
  },
]
</script>

<template>
  <div
    ref="root"
    class="portal-shell"
    :data-portal-theme="portalTheme"
    :class="{ 'is-motion-idle': motionIdle }"
  >
    <div class="atmosphere" aria-hidden="true" />

    <PortalTopBar
      v-if="showNavLinks"
      :subtitle="mode === 'register' ? 'INVITE REGISTRATION' : 'ACCOUNT SIGN IN'"
      scrolled-subtitle="LEARNING OS ACCOUNT"
    />

    <main class="auth-main" aria-labelledby="owner-gate-title">
      <div class="portal-layout auth-grid">
        <!-- LEFT INDUSTRIAL SHOWCASE -->
        <aside class="auth-showcase">
          <div v-if="normalizedInitialInvite" class="portal-panel auth-invite-banner" role="status">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <StatusBadge label="受邀加入 Learning OS · 邀请码已自动就绪" tone="ok" />
              <span class="portal-micro auth-invite-code">{{ normalizedInitialInvite }}</span>
            </div>
            <p class="mt-2.5 text-xs leading-relaxed text-[var(--p-muted)]">
              邀请码已自动填入右侧表单，填写邮箱、昵称并设置密码后即可立即初始化专属学习空间。
            </p>
          </div>

          <div class="auth-showcase-copy">
            <StatusBadge
              v-if="!normalizedInitialInvite"
              :label="mode === 'register' ? 'INVITE ONLY · 初始化专属空间' : 'ACCOUNT ACCESS · 进入个人工作台'"
              :tone="mode === 'register' ? 'ok' : 'neutral'"
            />
            <h1 id="owner-gate-title" class="auth-title">
              {{ mode === 'register' ? '开启你的' : '继续你的' }}
              <span class="portal-mark">{{ mode === 'register' ? '长期学习操作系统' : '深度学习心流' }}</span>
            </h1>
            <p class="auth-desc">
              {{
                mode === 'register'
                  ? '注册完成后自动创建你的个人学习空间与默认工作流，随时在 Web、桌面端与 AI Agent 间无缝同步。'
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

        <!-- RIGHT FAMILY AUTH CARD (Dk-shop Auth.vue lineage) -->
        <section class="portal-panel owner-card">
          <div class="auth-wordmark" aria-hidden="true">los<span>.</span></div>

          <template v-if="session.phase === 'unavailable'">
            <div class="grid gap-3 py-4 text-center">
              <p role="alert" class="portal-alert">暂时无法连接到服务，请检查网络后重试。</p>
              <button
                class="portal-btn-primary justify-self-center"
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
                <span class="portal-field">
                  <Mail class="size-4 shrink-0 text-[var(--p-muted)]" aria-hidden="true" />
                  <input
                    id="auth-email"
                    ref="email-input"
                    v-model="email"
                    name="email"
                    type="email"
                    autocomplete="email"
                    placeholder="name@example.com"
                    :readonly="session.unlocking"
                    required
                    autofocus
                  />
                </span>
              </label>

              <label v-if="mode === 'register'" class="auth-field" for="auth-display-name">
                <span>个人昵称</span>
                <span class="portal-field">
                  <User class="size-4 shrink-0 text-[var(--p-muted)]" aria-hidden="true" />
                  <input
                    id="auth-display-name"
                    v-model="displayName"
                    name="name"
                    type="text"
                    autocomplete="name"
                    placeholder="你的称呼"
                    maxlength="80"
                    :readonly="session.unlocking"
                    required
                  />
                </span>
              </label>

              <div class="auth-field">
                <label for="auth-password">
                  {{ mode === 'login' ? '密码' : '设置密码（8–128 位）' }}
                </label>
                <span class="portal-field">
                  <Lock class="size-4 shrink-0 text-[var(--p-muted)]" aria-hidden="true" />
                  <input
                    id="auth-password"
                    v-model="password"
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
                </span>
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
                <span class="portal-field">
                  <Ticket class="size-4 shrink-0 text-[var(--p-muted)]" aria-hidden="true" />
                  <input
                    id="auth-invite-code"
                    :value="inviteCode"
                    class="font-mono uppercase"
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
                </span>
              </div>

              <p v-if="activeError" id="owner-unlock-error" class="portal-alert" role="alert">
                {{ activeError }}
                <span v-if="isCoolingDown">（请等待 {{ session.retryAfterSeconds }} 秒后重试）</span>
              </p>

              <button
                class="portal-btn-primary portal-btn-lg mt-1 w-full"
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
                  <ArrowRight class="size-4" />
                </template>
              </button>
            </form>
          </template>

          <footer v-if="showNavLinks" class="owner-footer">
            <RouterLink class="portal-btn-ghost" to="/welcome">
              <ArrowLeft :size="13" /> 返回产品介绍
            </RouterLink>
            <RouterLink class="portal-btn-ghost" to="/docs">
              <BookOpen :size="13" /> 开发者文档
            </RouterLink>
          </footer>
        </section>
      </div>
    </main>

    <PortalFooter v-if="showNavLinks" />
  </div>
</template>

<style scoped>
.auth-main {
  flex: 1;
  display: grid;
  place-items: center;
  padding-block: clamp(24px, 4vw, 48px);
}

.auth-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 440px);
  gap: clamp(28px, 5vw, 64px);
  align-items: center;
}

.auth-showcase {
  display: grid;
  gap: 22px;
}

.auth-invite-banner {
  padding: 18px 20px;
  border-color: color-mix(in srgb, var(--p-status-ok) 35%, var(--p-line));
}

.auth-invite-code {
  padding: 3px 8px;
  border-radius: 6px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  color: var(--p-status-ok);
}

.auth-title {
  margin-top: 16px;
  font-size: clamp(28px, 3.4vw, 38px);
  line-height: 1.2;
  font-weight: 660;
  letter-spacing: -0.03em;
}

.auth-desc {
  margin-top: 12px;
  font-size: 13.5px;
  line-height: 1.72;
  color: var(--p-muted);
}

.auth-points {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 14px;
}

.auth-point {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.auth-point-icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  border: 1px solid var(--p-line-strong);
  background: var(--p-surface);
  color: var(--p-text);
  flex-shrink: 0;
}

.auth-point h2 {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--p-text);
}

.auth-point p {
  margin-top: 3px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--p-muted);
}

.owner-card {
  width: 100%;
  display: grid;
  gap: 18px;
  padding: clamp(22px, 4vw, 32px);
}

.auth-wordmark {
  text-align: center;
  font-size: 36px;
  font-weight: 800;
  letter-spacing: -0.08em;
  line-height: 1;
  color: var(--p-text);
}

.auth-wordmark span {
  color: var(--p-muted);
}

.auth-mode-tabs {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 4px;
  padding: 4px;
  border: 1px solid var(--p-line);
  border-radius: 10px;
  background: var(--p-bg);
}

.auth-mode-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 10px 8px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--p-muted);
  font-size: 12.5px;
  font-weight: 550;
  cursor: pointer;
  transition: background 0.16s, color 0.16s, box-shadow 0.16s;
}

.auth-mode-tab.is-active {
  background: var(--p-surface-elevated);
  color: var(--p-text);
  box-shadow: var(--p-inset), 0 2px 5px var(--p-shadow);
}

.owner-form {
  display: grid;
  gap: 14px;
}

.auth-field {
  display: grid;
  gap: 6px;
  font-size: 12.5px;
  color: var(--p-muted);
}

.auth-eye-btn {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--p-muted);
  cursor: pointer;
  flex-shrink: 0;
}

.auth-eye-btn:hover {
  background: var(--p-glass-hover);
  color: var(--p-text);
}

.auth-password-hint {
  font-size: 11.5px;
  color: var(--p-faint);
}

.auth-password-hint.is-valid {
  color: var(--p-status-ok);
}

.auth-password-hint.is-short,
.auth-password-hint.is-invalid {
  color: var(--p-status-warn);
}

.auth-invite-ready-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid color-mix(in srgb, var(--p-status-ok) 35%, transparent);
  color: var(--p-status-ok);
  font-size: 11px;
  font-weight: 600;
}

.owner-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--p-line);
}

@media (max-width: 880px) {
  .auth-grid {
    grid-template-columns: minmax(0, 1fr);
    max-width: 440px;
  }
  .auth-points {
    display: none;
  }
}
</style>
