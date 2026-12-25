<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import {
  Activity,
  ArrowLeft,
  BookOpen,
  Building2,
  Check,
  Layers,
  Monitor,
  Moon,
  Plus,
  ShieldCheck,
  Sun,
  Users,
  Workflow,
  Zap,
} from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useHealthQuery, useUpdateWorkspaceMutation, useWorkspacesQuery } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import AccountSecuritySection from '@/modules/auth/AccountSecuritySection.vue'
import AdminConsoleSection from '@/modules/auth/AdminConsoleSection.vue'
import OwnerLockButton from '@/modules/auth/OwnerLockButton.vue'
import NotionSettingsCard from '@/modules/integration/NotionSettingsCard.vue'
import { themeOptions } from '@/modules/workbench/navigation'
import CreateWorkspaceModal from '@/modules/workspace/CreateWorkspaceModal.vue'
import TeamCollaborationSection from '@/modules/workspace/TeamCollaborationSection.vue'
import WorkspaceExportCard from '@/modules/workspace/WorkspaceExportCard.vue'
import WorkspaceImportCard from '@/modules/workspace/WorkspaceImportCard.vue'
import WorkflowSettings from '@/modules/workspace/WorkflowSettings.vue'
import { getLastWorkbenchPath } from '@/router'
import { useOwnerSessionStore } from '@/stores/ownerSession'
import { accentColors, useWorkbenchStore, type DefaultHome } from '@/stores/workbench'
import AiConnectionsView from './AiConnectionsView.vue'

const store = useWorkbenchStore()
const session = useOwnerSessionStore()
const route = useRoute()
const router = useRouter()
const workspaces = useWorkspacesQuery()
const health = useHealthQuery()
const update = useUpdateWorkspaceMutation()

const workspaceList = computed(() => workspaces.data.value ?? [])
const workspace = computed(() => workspaceList.value.find(space => space.id === store.activeWorkspaceId) ?? null)
const createWorkspaceOpen = ref(false)

watch(workspaceList, (list) => {
  if (!workspaces.isSuccess.value) return
  if (!list.some((space) => space.id === store.activeWorkspaceId)) {
    store.setActiveWorkspaceId(list[0]?.id ?? null)
  }
}, { immediate: true })

interface SettingsSectionItem {
  id: string
  label: string
  icon: typeof Monitor
  to: string
}

interface SettingsSectionGroup {
  id: string
  label: string
  items: SettingsSectionItem[]
}

const sectionGroups = computed<SettingsSectionGroup[]>(() => {
  const groups: SettingsSectionGroup[] = [
    {
      id: 'personal',
      label: '个人账户',
      items: [
        { id: 'account', label: '账号与安全', icon: ShieldCheck, to: '/settings/account' },
        { id: 'appearance', label: '外观与偏好', icon: Monitor, to: '/settings/appearance' },
        { id: 'about', label: '快捷键与系统状态', icon: Activity, to: '/settings/about' },
      ],
    },
  ]
  if (session.isAdmin) {
    groups.push({
      id: 'system',
      label: '系统管理',
      items: [
        { id: 'admin', label: '用户与邀请管理', icon: Users, to: '/settings/admin' },
      ],
    })
  }
  groups.push({
    id: 'workspace-group',
    label: '学习空间',
    items: [
      { id: 'workspace', label: '空间与外部集成', icon: Building2, to: '/settings/workspace' },
      { id: 'teams', label: '团队与空间分组', icon: Users, to: '/settings/teams' },
      { id: 'workflow', label: '工作流与任务模板', icon: Workflow, to: '/settings/workflow' },
      { id: 'ai-connections', label: 'AI 连接与 MCP', icon: Zap, to: '/settings/ai-connections' },
    ],
  })
  return groups
})

const allSections = computed(() => sectionGroups.value.flatMap(g => g.items))
const section = computed(() => {
  const target = route.meta.section ?? route.params.section
  if (!target) {
    return allSections.value.find(item => item.id === 'appearance') ?? allSections.value[0]!
  }
  return allSections.value.find(item => item.id === target)
    ?? allSections.value.find(item => item.id === 'appearance')
    ?? allSections.value[0]!
})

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

const workspaceChoiceOptions = computed(() =>
  workspaceList.value.map(space => ({ value: space.id, label: space.name })),
)

const activeWorkspaceModel = computed({
  get: () => workspace.value?.id ?? '',
  set: (id: string) => {
    if (id) store.setActiveWorkspaceId(id)
  },
})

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
  { label: '全局', items: [['⌘K / Ctrl+K', '搜索与命令'], ['⌘, / Ctrl+,', '打开或返回设置'], ['?', '查找快捷键'], ['[', '展开或收起侧栏'], ['C', '快速新建任务']] },
  { label: '任务', items: [['S', '更改状态'], ['P', '更改优先级'], ['M', '更改所属板块'], ['H', '暂缓'], ['↑ / ↓', '详情中切换任务'], ['Esc', '关闭任务详情'], ['⌘↵ / Ctrl+Enter', '发送学习进展']] },
  { label: '收件箱', items: [['S', '更改状态'], ['P', '更改优先级'], ['M', '整理归属'], ['H', '暂缓']] },
]

function returnToWorkbench() {
  void router.push(getLastWorkbenchPath())
}

function handleWorkspaceCreated(created: WorkspaceResponse) {
  store.setActiveWorkspaceId(created.id)
  store.pushToast(`已创建学习空间「${created.name}」`, 'success')
}

function handleSettingsShortcut(event: KeyboardEvent) {
  if (event.defaultPrevented || event.repeat || event.isComposing) return
  if ((event.metaKey || event.ctrlKey) && !event.altKey && !event.shiftKey && event.key === ',') {
    event.preventDefault()
    returnToWorkbench()
    return
  }
  if (event.key !== 'Escape') return
  if (createWorkspaceOpen.value) return
  if (document.querySelector('dialog[open], [popover]:popover-open, .los-modal-backdrop')) return
  const active = document.activeElement
  if (active instanceof HTMLElement && (active.tagName === 'INPUT' || active.tagName === 'TEXTAREA' || active.tagName === 'SELECT' || active.isContentEditable)) {
    return
  }
  event.preventDefault()
  returnToWorkbench()
}

onMounted(() => window.addEventListener('keydown', handleSettingsShortcut))
onUnmounted(() => window.removeEventListener('keydown', handleSettingsShortcut))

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
      <button
        type="button"
        class="wb-row los-settings-back w-full"
        aria-label="返回工作台"
        title="返回工作台 (Esc / ⌘,)"
        @click="returnToWorkbench"
      >
        <ArrowLeft class="size-4 shrink-0" />
        <span class="font-medium text-[var(--text-primary)]">返回工作台</span>
      </button>

      <div v-for="group in sectionGroups" :key="group.id" class="los-settings-nav-group">
        <div class="los-settings-group-header">
          <span>{{ group.label }}</span>
          <span
            v-if="group.id === 'workspace-group' && workspace"
            class="truncate text-[11px] font-normal text-[var(--text-secondary)]"
            :title="workspace.name"
          >
            {{ workspace.name }}
          </span>
        </div>
        <RouterLink
          v-for="item in group.items"
          :key="item.id"
          class="wb-row"
          :to="item.to"
          :class="{ 'is-active': section.id === item.id }"
        >
          <component :is="item.icon" class="size-4 shrink-0" /> {{ item.label }}
        </RouterLink>
      </div>

      <div class="los-settings-nav-group">
        <div class="los-settings-group-header">
          <span>开发者资源</span>
        </div>
        <RouterLink class="wb-row" to="/docs">
          <BookOpen class="size-4 shrink-0" /> 开发者文档 (/docs)
        </RouterLink>
      </div>
    </nav>

    <div class="los-settings-scroll">
      <div class="los-settings-page">
        <header class="flex flex-wrap items-center justify-between gap-2">
          <h1>{{ section.label }}</h1>
          <div class="flex flex-wrap items-center gap-2">
            <ChoiceMenu
              v-if="['workspace', 'workflow', 'ai-connections'].includes(section.id) && workspaceChoiceOptions.length > 1"
              v-model="activeWorkspaceModel"
              label="切换当前空间"
              :options="workspaceChoiceOptions"
            />
            <OwnerLockButton />
          </div>
        </header>

        <template v-if="section.id === 'appearance'">
          <section class="los-setting-card">
            <h2>界面主题</h2>
            <div class="los-theme-grid" role="group" aria-label="界面主题">
              <button
                v-for="item in themeOptions"
                :key="item.value"
                type="button"
                class="los-theme-card"
                :aria-pressed="store.theme === item.value"
                @click="store.setTheme(item.value)"
              >
                <span class="los-theme-preview" :class="`theme-${item.value}`"><i /><i /><i /></span>
                <span class="flex items-center gap-2">
                  <component :is="themeIcons[item.value]" class="size-4" />
                  {{ item.label }}
                  <Check v-if="store.theme === item.value" class="ml-auto size-4 text-[var(--accent)]" />
                </span>
              </button>
            </div>
          </section>
          <section class="los-setting-card">
            <h2>强调色</h2>
            <div class="los-swatch-row" role="group" aria-label="强调色">
              <button
                v-for="color in accentColors"
                :key="color.value"
                type="button"
                class="los-swatch"
                :class="{ 'los-swatch--titanium': color.value === 'titanium' }"
                :aria-label="color.label"
                :title="color.label"
                :aria-pressed="store.accentColor === color.value"
                :style="{ '--swatch': color.swatch }"
                @click="store.setAccentColor(color.value)"
              >
                <Check v-if="store.accentColor === color.value" class="size-3.5" />
              </button>
            </div>
          </section>
          <section class="los-setting-card">
            <h2>启动与布局</h2>
            <div class="los-setting-row">
              <span>默认启动页</span>
              <ChoiceMenu
                v-model="homepage"
                label="选择默认启动页"
                :options="[{ value: '/', label: '知识图谱' }, { value: '/dashboard', label: '仪表盘' }, { value: '/my-tasks', label: '我的任务' }]"
              />
            </div>
            <label class="los-setting-row">
              默认展开侧栏
              <input type="checkbox" :checked="store.sidebarDefaultOpen" @change="store.setSidebarOpen(($event.target as HTMLInputElement).checked)" />
            </label>
            <label class="los-setting-row">
              默认展开右侧属性栏
              <input type="checkbox" :checked="store.inspectorOpen" @change="store.setInspectorOpen(($event.target as HTMLInputElement).checked)" />
            </label>
          </section>
        </template>

        <TeamCollaborationSection v-else-if="section.id === 'teams'" />
        <AccountSecuritySection v-else-if="section.id === 'account'" />
        <AdminConsoleSection v-else-if="section.id === 'admin' && session.isAdmin" />

        <template v-else-if="section.id === 'workspace'">
          <section class="los-setting-card">
            <header class="flex flex-wrap justify-between gap-2">
              <h2>空间资料</h2>
              <button type="button" class="wb-button wb-outlined" @click="createWorkspaceOpen = true">
                <Plus class="size-3.5" /> 新建空间
              </button>
            </header>
            <form v-if="workspace" class="grid gap-3" @submit.prevent="saveWorkspace">
              <label class="los-field">空间名称<input v-model="workspaceName" class="wb-field" required maxlength="120" /></label>
              <label class="los-field">空间描述<textarea class="wb-field" rows="2" disabled placeholder="当前服务版本未提供空间描述" /></label>
              <label class="los-field">任务编号前缀<input class="wb-field font-mono" :value="workspace.issuePrefix" readonly aria-describedby="workspace-prefix-note" /></label>
              <p id="workspace-prefix-note" class="los-muted">前缀在创建空间时设定。</p>
              <p v-if="error" role="alert" class="wb-error">{{ error }}</p>
              <button
                type="submit"
                class="wb-button wb-primary justify-self-end"
                :disabled="!workspaceName.trim() || workspaceName.trim() === workspace.name || update.isPending.value"
              >
                保存更改
              </button>
            </form>
            <p v-else-if="workspaces.isPending.value" role="status">正在加载学习空间…</p>
            <div v-else-if="workspaces.isError.value" role="alert">
              空间加载失败 <button type="button" class="wb-button" @click="workspaces.refetch()">重试</button>
            </div>
            <p v-else class="los-muted">尚未创建学习空间</p>
          </section>
          <WorkspaceExportCard v-if="workspace" :key="`export-${workspace.id}`" :workspace="workspace" />
          <WorkspaceImportCard v-if="workspace" :key="`import-${workspace.id}`" :workspace="workspace" />
          <NotionSettingsCard v-if="workspace" :key="workspace.id" :workspace-id="workspace.id" />
        </template>

        <template v-else-if="section.id === 'workflow'">
          <WorkflowSettings v-if="workspace" :key="workspace.id" :workspace-id="workspace.id" />
          <section v-else class="los-setting-card">
            <p class="los-muted">请先选择或创建学习空间。</p>
            <button type="button" class="wb-button wb-outlined justify-self-start" @click="createWorkspaceOpen = true">
              <Plus class="size-3.5" /> 新建空间
            </button>
          </section>
        </template>

        <AiConnectionsView v-else-if="section.id === 'ai-connections'" embedded />

        <template v-else>
          <section class="los-setting-card">
            <header class="flex flex-wrap items-center justify-between gap-2">
              <h2>后端 API</h2>
              <button type="button" class="wb-button wb-outlined" :disabled="health.isFetching.value" @click="health.refetch()">重新检查</button>
            </header>
            <p role="status" class="flex items-center gap-2">
              <span class="status-dot" :style="{ background: healthStatus === '已连接' ? 'var(--status-green)' : 'var(--status-gray)' }" />
              {{ healthStatus }} <code class="los-muted">/api/v1/health</code>
            </p>
          </section>
          <section v-for="group in shortcuts" :key="group.label" class="los-setting-card">
            <h2 class="flex items-center gap-2"><Layers class="size-4" /> {{ group.label }}</h2>
            <dl class="los-settings-rows">
              <div v-for="[key, label] in group.items" :key="key" class="los-setting-row">
                <dt>{{ label }}</dt>
                <dd><kbd>{{ key }}</kbd></dd>
              </div>
            </dl>
          </section>
        </template>
      </div>
    </div>

    <CreateWorkspaceModal
      :open="createWorkspaceOpen"
      @close="createWorkspaceOpen = false"
      @created="handleWorkspaceCreated"
    />
  </div>
</template>
