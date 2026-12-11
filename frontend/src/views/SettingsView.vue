<script setup lang="ts">
import { computed, inject, ref, watch } from 'vue'
import { Activity, Building2, Check, Layers, Monitor, Moon, ShieldCheck, Sun, Users, Workflow, Zap } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useHealthQuery, useUpdateWorkspaceMutation, useWorkspacesQuery } from '@/api/queries'
import AccountSecuritySection from '@/modules/auth/AccountSecuritySection.vue'
import AdminConsoleSection from '@/modules/auth/AdminConsoleSection.vue'
import OwnerLockButton from '@/modules/auth/OwnerLockButton.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { openWorkspaceCreateKey, themeOptions } from '@/modules/workbench/navigation'
import WorkflowSettings from '@/modules/workspace/WorkflowSettings.vue'
import NotionSettingsCard from '@/modules/integration/NotionSettingsCard.vue'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { accentColors, useWorkbenchStore, type DefaultHome } from '@/stores/workbench'
import AiConnectionsView from './AiConnectionsView.vue'

const store = useWorkbenchStore()
const session = useOwnerSessionStore()
const route = useRoute()
const createWorkspace = inject(openWorkspaceCreateKey)
const workspaces = useWorkspacesQuery()
const health = useHealthQuery()
const update = useUpdateWorkspaceMutation()
const workspace = computed(() => workspaces.data.value?.find(space => space.id === store.activeWorkspaceId))
const sections = computed(() => {
  const base = [
    { id: 'appearance', label: '外观与偏好', icon: Monitor, to: '/settings' },
    { id: 'account', label: '账号与安全', icon: ShieldCheck, to: '/settings/account' },
    { id: 'workspace', label: '当前学习空间', icon: Building2, to: '/settings/workspace' },
    { id: 'workflow', label: '工作流与任务模板', icon: Workflow, to: '/settings/workflow' },
    { id: 'ai-connections', label: 'AI 连接与 MCP', icon: Zap, to: '/settings/ai-connections' },
    { id: 'about', label: '快捷键与系统状态', icon: Activity, to: '/settings/about' },
  ]
  if (session.isAdmin) {
    base.splice(2, 0, { id: 'admin', label: '用户与邀请管理', icon: Users, to: '/settings/admin' })
  }
  return base
})
const section = computed(() => sections.value.find(item => item.id === (route.meta.section ?? route.params.section)) ?? sections.value[0]!)
const themeIcons = { light: Sun, dark: Moon, system: Monitor }
const homepage = computed({
  get: () => store.defaultHome,
  set: (home: DefaultHome) => store.setDefaultHome(home),
})
const workspaceName = ref('')
const error = ref('')
watch(() => [workspace.value?.id, workspace.value?.name] as const, ([, name]) => {
  workspaceName.value = name ?? ''
  error.value = ''
}, { immediate: true })

const healthStatus = computed(() => {
  if (health.isFetching.value && !health.data.value) return '正在检测'
  if (health.isError.value) return normalizeApiError(health.error.value).status === 503 ? '服务降级' : '未连接'
  return health.data.value?.status?.toLowerCase() === 'up' ? '已连接' : '服务异常'
})
watch(() => section.value.id, (id, _, onCleanup) => {
  if (id !== 'about') return
  void health.refetch()
  const timer = window.setInterval(() => { if (!document.hidden) void health.refetch() }, 30_000)
  onCleanup(() => window.clearInterval(timer))
}, { immediate: true })

const shortcuts = [
  { label: '全局', items: [['⌘K / Ctrl+K', '搜索与命令'], ['⌘, / Ctrl+,', '打开设置'], ['?', '查找快捷键'], ['[', '展开或收起侧栏'], ['C', '快速新建任务']] },
  { label: '任务', items: [['S', '更改状态'], ['P', '更改优先级'], ['M', '更改所属板块'], ['H', '暂缓'], ['↑ / ↓', '详情中切换任务'], ['Esc', '关闭任务详情'], ['⌘↵ / Ctrl+Enter', '发送学习进展']] },
  { label: '收件箱', items: [['S', '更改状态'], ['P', '更改优先级'], ['M', '整理归属'], ['H', '暂缓']] },
]

async function saveWorkspace() {
  const current = workspace.value
  const name = workspaceName.value.trim()
  if (!current || !name || name === current.name || update.isPending.value) return
  error.value = ''
  try {
    await update.mutateAsync({ workspaceId: current.id, payload: { version: current.version, name } })
    store.pushToast('已更新空间名称', 'success')
  } catch (err) {
    if (workspace.value?.id === current.id) error.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <div class="los-settings">
    <nav class="los-settings-nav" aria-label="设置分类">
      <RouterLink v-for="item in sections" :key="item.id" class="wb-row" :to="item.to"
        :class="{ 'is-active': section.id === item.id }">
        <component :is="item.icon" class="size-4 shrink-0" /> {{ item.label }}
      </RouterLink>
    </nav>
    <div class="los-settings-scroll">
      <div class="los-settings-page">
        <header class="flex flex-wrap items-center justify-between gap-2">
          <h1>{{ section.label }}</h1>
          <OwnerLockButton />
        </header>
        <template v-if="section.id === 'appearance'">
          <section class="los-setting-card">
            <h2>界面主题</h2>
            <div class="los-theme-grid" role="group" aria-label="界面主题">
              <button v-for="item in themeOptions" :key="item.value" type="button" class="los-theme-card"
                :aria-pressed="store.theme === item.value" @click="store.setTheme(item.value)">
                <span class="los-theme-preview" :class="`theme-${item.value}`"><i /><i /><i /></span>
                <span class="flex items-center gap-2"><component :is="themeIcons[item.value]" class="size-4" />
                  {{ item.label }} <Check v-if="store.theme === item.value" class="ml-auto size-4 text-[var(--accent)]" /></span>
              </button>
            </div>
          </section>
          <section class="los-setting-card">
            <h2>强调色</h2>
            <div class="los-swatch-row" role="group" aria-label="强调色">
              <button v-for="color in accentColors" :key="color.value" type="button" class="los-swatch"
                :aria-label="color.label" :title="color.label" :aria-pressed="store.accentColor === color.value"
                :style="{ '--swatch': color.swatch }" @click="store.setAccentColor(color.value)">
                <Check v-if="store.accentColor === color.value" class="size-3.5" />
              </button>
            </div>
          </section>
          <section class="los-setting-card">
            <h2>启动与布局</h2>
            <div class="los-setting-row"><span>默认启动页</span>
              <ChoiceMenu v-model="homepage" label="选择默认启动页"
                :options="[{ value: '/', label: '知识图谱' }, { value: '/dashboard', label: '仪表盘' }, { value: '/my-tasks', label: '我的任务' }]" />
            </div>
            <label class="los-setting-row">默认展开侧栏<input type="checkbox" :checked="store.sidebarDefaultOpen" @change="store.setSidebarOpen(($event.target as HTMLInputElement).checked)" /></label>
            <label class="los-setting-row">默认展开右侧属性栏<input type="checkbox" :checked="store.inspectorOpen" @change="store.setInspectorOpen(($event.target as HTMLInputElement).checked)" /></label>
          </section>
        </template>

        <AccountSecuritySection v-else-if="section.id === 'account'" />
        <AdminConsoleSection v-else-if="section.id === 'admin' && session.isAdmin" />
        <template v-else-if="section.id === 'workspace'">
          <section class="los-setting-card">
            <header class="flex flex-wrap justify-between gap-2">
              <h2>空间资料</h2>
              <button v-if="createWorkspace" type="button" class="wb-button wb-outlined" @click="createWorkspace">新建空间</button>
            </header>
            <form v-if="workspace" class="grid gap-3" @submit.prevent="saveWorkspace">
              <label class="los-field">空间名称<input v-model="workspaceName" class="wb-field" required maxlength="120" /></label>
              <label class="los-field">空间描述<textarea class="wb-field" rows="2" disabled placeholder="当前服务版本未提供空间描述" /></label>
              <label class="los-field">任务编号前缀<input class="wb-field font-mono" :value="workspace.issuePrefix" readonly aria-describedby="workspace-prefix-note" /></label>
              <p id="workspace-prefix-note" class="los-muted">前缀在创建空间时设定。</p>
              <p v-if="error" role="alert" class="wb-error">{{ error }}</p>
              <button type="submit" class="wb-button wb-primary justify-self-end"
                :disabled="!workspaceName.trim() || workspaceName.trim() === workspace.name || update.isPending.value">保存更改</button>
            </form>
            <p v-else-if="workspaces.isPending.value" role="status">正在加载学习空间…</p>
            <div v-else-if="workspaces.isError.value" role="alert">空间加载失败 <button type="button" class="wb-button" @click="workspaces.refetch()">重试</button></div>
            <p v-else class="los-muted">尚未创建学习空间</p>
          </section>
          <NotionSettingsCard v-if="workspace" :key="workspace.id" :workspace-id="workspace.id" />
        </template>

        <template v-else-if="section.id === 'workflow'">
          <WorkflowSettings v-if="workspace" :key="workspace.id" :workspace-id="workspace.id" />
          <section v-else class="los-setting-card">
            <p class="los-muted">请先选择或创建学习空间。</p>
            <RouterLink to="/settings/workspace" class="wb-button wb-outlined justify-self-start">空间设置</RouterLink>
          </section>
        </template>
        <AiConnectionsView v-else-if="section.id === 'ai-connections'" embedded />
        <template v-else>
          <section class="los-setting-card">
            <header class="flex flex-wrap items-center justify-between gap-2">
              <h2>后端 API</h2>
              <button type="button" class="wb-button wb-outlined" :disabled="health.isFetching.value" @click="health.refetch()">重新检查</button>
            </header>
            <p role="status" class="flex items-center gap-2"><span class="status-dot" :style="{background: healthStatus === '已连接' ? 'var(--status-green)' : 'var(--status-gray)'}" />
              {{ healthStatus }} <code class="los-muted">/api/v1/health</code></p>
          </section>
          <section v-for="group in shortcuts" :key="group.label" class="los-setting-card">
            <h2 class="flex items-center gap-2"><Layers class="size-4" /> {{ group.label }}</h2>
            <dl class="los-settings-rows">
              <div v-for="[key, label] in group.items" :key="key" class="los-setting-row"><dt>{{ label }}</dt><dd><kbd>{{ key }}</kbd></dd></div>
            </dl>
          </section>
        </template>
      </div>
    </div>
  </div>
</template>
