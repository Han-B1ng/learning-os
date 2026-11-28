<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute } from 'vue-router'
import {
  Activity,
  AlertCircle,
  Gauge,
  Inbox,
  Loader2,
  Monitor,
  Moon,
  Network,
  PanelLeftClose,
  PanelLeftOpen,
  Plus,
  Send,
  Sun,
  X,
} from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCaptureInboxMutation,
  useHealthQuery,
  useInboxQuery,
  useWorkspacesQuery,
} from '@/api/queries'
import KnowledgeTreePanel from '@/modules/tree/KnowledgeTreePanel.vue'
import WorkspaceSwitcher from '@/modules/workspace/WorkspaceSwitcher.vue'
import { type ThemePreference, useWorkbenchStore } from '@/stores/workbench'

const route = useRoute()
const store = useWorkbenchStore()

const workspacesQuery = useWorkspacesQuery()
const healthQuery = useHealthQuery()
const captureMutation = useCaptureInboxMutation()

const switcherRef = ref<InstanceType<typeof WorkspaceSwitcher> | null>(null)
const quickCaptureInputRef = ref<HTMLInputElement | null>(null)
const quickCaptureText = ref('')

const workspaces = computed(() => workspacesQuery.data.value ?? [])

const activeWorkspace = computed(() => {
  if (workspaces.value.length === 0) return null
  const found = workspaces.value.find((w) => w.id === store.activeWorkspaceId)
  return found ?? workspaces.value[0] ?? null
})

watch(
  activeWorkspace,
  (ws) => {
    if (ws && ws.id !== store.activeWorkspaceId) {
      store.setActiveWorkspaceId(ws.id)
    } else if (!ws && workspacesQuery.isSuccess.value && store.activeWorkspaceId !== null) {
      store.setActiveWorkspaceId(null)
    }
  },
  { immediate: true },
)

const inboxQuery = useInboxQuery(() => activeWorkspace.value?.id ?? null)
const inboxCount = computed(() => inboxQuery.data.value?.length ?? 0)

const isBenchmarkRoute = computed(() => route.name === 'graph-benchmark')

const currentViewTitle = computed(() => {
  if (route.name === 'inbox') return 'Inbox'
  if (route.name === 'graph-benchmark') return 'G6 性能压测（HAN-203）'
  return activeWorkspace.value ? `${activeWorkspace.value.name} · 知识图谱` : '知识图谱'
})

async function handleQuickCapture() {
  const title = quickCaptureText.value.trim()
  const wsId = activeWorkspace.value?.id
  if (!title || !wsId || captureMutation.isPending.value) return

  try {
    await captureMutation.mutateAsync({
      workspaceId: wsId,
      payload: { title },
    })
    quickCaptureText.value = ''
    store.pushToast(`已捕获到 Inbox：「${title}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function handleGlobalKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    quickCaptureInputRef.value?.focus()
  }
}

const themeOptions: { value: ThemePreference; label: string }[] = [
  { value: 'system', label: '系统' },
  { value: 'light', label: '浅色' },
  { value: 'dark', label: '深色' },
]

onMounted(() => {
  store.initThemeSync()
  window.addEventListener('keydown', handleGlobalKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleGlobalKeydown)
})
</script>

<template>
  <div class="flex h-screen w-screen overflow-hidden bg-[var(--bg-app)] text-[var(--text-primary)]">
    <!-- Left Collapsible Sidebar -->
    <aside
      v-show="!store.sidebarCollapsed"
      class="flex h-full w-64 shrink-0 flex-col border-r border-[var(--border-subtle)] bg-[var(--bg-sidebar)]"
      aria-label="主导航侧栏"
    >
      <WorkspaceSwitcher
        ref="switcherRef"
        :workspaces="workspaces"
        :active-workspace="activeWorkspace"
      />

      <!-- Primary Navigation -->
      <nav class="space-y-0.5 border-b border-[var(--border-subtle)] p-2" aria-label="工作台视图">
        <RouterLink
          to="/"
          class="flex items-center justify-between rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors"
          :class="
            route.name === 'graph'
              ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]'
              : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]'
          "
        >
          <span class="flex items-center gap-2">
            <Network class="h-3.5 w-3.5" />
            <span>Graph</span>
          </span>
        </RouterLink>

        <RouterLink
          to="/inbox"
          class="flex items-center justify-between rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors"
          :class="
            route.name === 'inbox'
              ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]'
              : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]'
          "
        >
          <span class="flex items-center gap-2">
            <Inbox class="h-3.5 w-3.5" />
            <span>Inbox</span>
          </span>
          <span
            v-if="activeWorkspace && inboxCount > 0"
            class="tabular-nums rounded bg-[var(--bg-surface)] px-1.5 py-0.5 font-mono text-[10px] text-[var(--text-secondary)] border border-[var(--border-subtle)]"
          >
            {{ inboxCount }}
          </span>
        </RouterLink>

        <RouterLink
          to="/dev/graph-benchmark"
          class="flex items-center justify-between rounded-md px-2.5 py-1.5 text-xs font-medium transition-colors"
          :class="
            route.name === 'graph-benchmark'
              ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]'
              : 'text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]'
          "
        >
          <span class="flex items-center gap-2">
            <Gauge class="h-3.5 w-3.5" />
            <span>HAN-203 压测</span>
          </span>
          <span class="rounded bg-[var(--bg-surface-subtle)] px-1 text-[10px] text-[var(--text-muted)]">
            DEV
          </span>
        </RouterLink>
      </nav>

      <!-- Expandable Knowledge Tree -->
      <KnowledgeTreePanel
        v-if="activeWorkspace"
        :workspace-id="activeWorkspace.id"
      />
      <div
        v-else
        class="flex flex-1 items-center justify-center p-4 text-center text-xs text-[var(--text-muted)]"
      >
        创建 Workspace 后即可管理无限层级知识树
      </div>

      <!-- Footer: Theme Switcher + Backend Health -->
      <div class="border-t border-[var(--border-subtle)] p-2.5 space-y-2">
        <div
          class="grid grid-cols-3 gap-1 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] p-0.5"
          role="group"
          aria-label="主题外观切换"
        >
          <button
            v-for="opt in themeOptions"
            :key="opt.value"
            type="button"
            class="flex items-center justify-center gap-1 rounded py-1 text-[11px] font-medium transition-colors"
            :class="
              store.theme === opt.value
                ? 'bg-[var(--bg-surface)] text-[var(--text-primary)] shadow-xs'
                : 'text-[var(--text-muted)] hover:text-[var(--text-primary)]'
            "
            :title="
              opt.value === 'system'
                ? `跟随系统（当前：${store.systemPrefersDark ? '深色' : '浅色'}）`
                : opt.label
            "
            @click="store.setTheme(opt.value)"
          >
            <Monitor v-if="opt.value === 'system'" class="h-3 w-3" />
            <Sun v-else-if="opt.value === 'light'" class="h-3 w-3" />
            <Moon v-else class="h-3 w-3" />
            <span>{{ opt.label }}</span>
          </button>
        </div>

        <div class="flex items-center justify-between px-1 text-[11px] text-[var(--text-muted)]">
          <span class="flex items-center gap-1.5">
            <Activity class="h-3 w-3" />
            <span>Backend API</span>
          </span>
          <span
            v-if="healthQuery.isSuccess.value"
            class="inline-flex items-center gap-1 font-medium text-[var(--status-green)]"
          >
            <span class="h-1.5 w-1.5 rounded-full bg-current" />
            正常
          </span>
          <span
            v-else-if="healthQuery.isLoading.value"
            class="text-[var(--text-muted)]"
          >
            检测中…
          </span>
          <span v-else class="text-red-500">未连接</span>
        </div>
      </div>
    </aside>

    <!-- Main Column -->
    <div class="flex min-w-0 flex-1 flex-col">
      <!-- Top Bar with Quick Capture -->
      <header
        class="flex h-12 shrink-0 items-center justify-between gap-3 border-b border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3"
      >
        <div class="flex min-w-0 items-center gap-2">
          <button
            type="button"
            class="flex h-7 w-7 items-center justify-center rounded-md text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
            :title="store.sidebarCollapsed ? '展开侧栏' : '折叠侧栏'"
            :aria-label="store.sidebarCollapsed ? '展开侧栏' : '折叠侧栏'"
            @click="store.toggleSidebar()"
          >
            <PanelLeftOpen v-if="store.sidebarCollapsed" class="h-4 w-4" />
            <PanelLeftClose v-else class="h-4 w-4" />
          </button>

          <h1 class="truncate text-sm font-semibold text-[var(--text-primary)]">
            {{ currentViewTitle }}
          </h1>
        </div>

        <!-- Global Quick Capture Bar -->
        <form
          v-if="activeWorkspace && !isBenchmarkRoute"
          class="flex w-full max-w-md items-center gap-1.5 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-app)] px-2.5 py-1 focus-within:border-[var(--accent)]"
          @submit.prevent="handleQuickCapture"
        >
          <input
            ref="quickCaptureInputRef"
            v-model="quickCaptureText"
            type="text"
            maxlength="300"
            placeholder="快速捕获想法到 Inbox… 回车保存"
            aria-label="快速捕获想法到 Inbox"
            class="min-w-0 flex-1 bg-transparent text-xs text-[var(--text-primary)] outline-none placeholder:text-[var(--text-muted)]"
          />
          <kbd
            class="hidden rounded border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-1 py-0.5 font-mono text-[10px] text-[var(--text-muted)] sm:inline-block"
          >
            ⌘K
          </kbd>
          <button
            type="submit"
            :disabled="!quickCaptureText.trim() || captureMutation.isPending.value"
            class="flex h-6 items-center gap-1 rounded bg-[var(--accent)] px-2 text-[11px] font-medium text-white hover:opacity-90 disabled:opacity-40"
          >
            <Loader2 v-if="captureMutation.isPending.value" class="h-3 w-3 animate-spin" />
            <Send v-else class="h-3 w-3" />
            <span>捕获</span>
          </button>
        </form>
      </header>

      <!-- Main Stage -->
      <main class="relative min-h-0 flex-1 overflow-hidden">
        <!-- Benchmark route always accessible even without backend / workspaces -->
        <RouterView v-if="isBenchmarkRoute" />

        <!-- Workspaces loading -->
        <div
          v-else-if="workspacesQuery.isLoading.value"
          class="flex h-full items-center justify-center gap-2 text-sm text-[var(--text-muted)]"
        >
          <Loader2 class="h-4 w-4 animate-spin" />
          <span>正在加载学习空间…</span>
        </div>

        <!-- Workspaces error -->
        <div
          v-else-if="workspacesQuery.isError.value"
          class="flex h-full items-center justify-center p-6"
        >
          <div class="max-w-md rounded-xl border border-[var(--border-strong)] bg-[var(--bg-surface)] p-6 text-center shadow-sm">
            <AlertCircle class="mx-auto h-8 w-8 text-red-500" />
            <h2 class="mt-3 text-base font-semibold text-[var(--text-primary)]">
              无法获取 Workspace 列表
            </h2>
            <p class="mt-1.5 text-xs leading-relaxed text-[var(--text-secondary)]">
              {{ normalizeApiError(workspacesQuery.error.value).message }}
            </p>
            <div class="mt-4 flex items-center justify-center gap-2">
              <button
                type="button"
                class="rounded-md bg-[var(--accent)] px-3.5 py-1.5 text-xs font-medium text-white hover:opacity-90"
                @click="workspacesQuery.refetch()"
              >
                重新连接
              </button>
              <RouterLink
                to="/dev/graph-benchmark"
                class="rounded-md border border-[var(--border-strong)] px-3.5 py-1.5 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
              >
                进入 HAN-203 离线压测
              </RouterLink>
            </div>
          </div>
        </div>

        <!-- First-time empty workspace onboarding -->
        <div
          v-else-if="!activeWorkspace"
          class="flex h-full items-center justify-center p-6"
        >
          <div class="max-w-md rounded-xl border border-[var(--border-strong)] bg-[var(--bg-surface)] p-6 text-center shadow-sm">
            <div
              class="mx-auto flex h-11 w-11 items-center justify-center rounded-xl bg-[var(--accent-soft)] text-[var(--accent)]"
            >
              <Network class="h-5 w-5" />
            </div>
            <h2 class="mt-3 text-base font-semibold text-[var(--text-primary)]">
              欢迎来到 Learning OS
            </h2>
            <p class="mt-1.5 text-xs leading-relaxed text-[var(--text-secondary)]">
              当前还没有任何学习空间（Workspace）。创建你的首个空间后，系统会自动初始化 6 个默认工作流状态，你可以立即构建知识树、浏览图谱和捕获 Inbox 想法。
            </p>
            <div class="mt-5 flex items-center justify-center gap-2">
              <button
                type="button"
                class="inline-flex items-center gap-1.5 rounded-md bg-[var(--accent)] px-4 py-2 text-xs font-medium text-white hover:opacity-90"
                @click="switcherRef?.openCreate()"
              >
                <Plus class="h-3.5 w-3.5" />
                <span>创建首个学习空间</span>
              </button>
              <RouterLink
                to="/dev/graph-benchmark"
                class="rounded-md border border-[var(--border-strong)] px-3.5 py-2 text-xs font-medium text-[var(--text-secondary)] hover:bg-[var(--bg-surface-hover)]"
              >
                G6 压测预览
              </RouterLink>
            </div>
          </div>
        </div>

        <!-- Active Workspace View -->
        <RouterView v-else />
      </main>
    </div>

    <!-- Toast Notifications -->
    <div
      v-if="store.toasts.length > 0"
      class="pointer-events-none fixed right-4 bottom-4 z-50 flex flex-col gap-2"
      aria-live="polite"
    >
      <div
        v-for="toast in store.toasts"
        :key="toast.id"
        class="pointer-events-auto flex max-w-sm items-center justify-between gap-3 rounded-lg border px-3 py-2 text-xs shadow-lg"
        :class="
          toast.kind === 'error'
            ? 'border-red-500/40 bg-[var(--bg-surface)] text-red-600 dark:text-red-400'
            : toast.kind === 'success'
              ? 'border-emerald-500/40 bg-[var(--bg-surface)] text-[var(--text-primary)]'
              : 'border-[var(--border-strong)] bg-[var(--bg-surface)] text-[var(--text-primary)]'
        "
      >
        <span>{{ toast.message }}</span>
        <button
          type="button"
          class="text-[var(--text-muted)] hover:text-[var(--text-primary)]"
          aria-label="关闭通知"
          @click="store.dismissToast(toast.id)"
        >
          <X class="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  </div>
</template>
