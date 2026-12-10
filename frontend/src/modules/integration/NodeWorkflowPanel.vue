<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ArrowLeft, GitBranch, Layers, Plus, RotateCcw, Save, Settings2, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { previewWorkflowMigration } from '@/api/tasks'
import {
  useCreateNodeWorkflowOverrideMutation,
  useCreateTemplateMutation,
  useDeleteNodeWorkflowOverrideMutation,
  useDeleteTemplateMutation,
  useEffectiveNodeWorkflowQuery,
  useNodeTemplatesQuery,
  useUpdateWorkflowStatusMutation,
} from '@/api/queries'
import type { TaskPriority, TaskTemplateView, UUID, WorkflowMigrationPreviewResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { PRIORITY_META, PRIORITY_ORDER } from '@/modules/tasks/taskGrouping'
import { useWorkbenchStore } from '@/stores/workbench'
import {
  formatWorkflowSourceLabel,
  WORKFLOW_CATEGORY_LABELS,
} from './notionUtils'

const props = defineProps<{
  workspaceId: UUID
  nodeId: UUID
  nodeName: string
}>()

const store = useWorkbenchStore()
const modalOpen = ref(false)
const activeTab = ref<'workflow' | 'templates'>('workflow')
const creatingTemplate = ref(false)
const templateNameInput = ref<HTMLInputElement | null>(null)
const pendingDeleteTemplate = ref<TaskTemplateView | null>(null)
const migrationPreview = ref<WorkflowMigrationPreviewResponse | null>(null)
const previewLoading = ref(false)
const batchSavingStatuses = ref(false)

const effectiveQuery = useEffectiveNodeWorkflowQuery(() => props.workspaceId, () => props.nodeId)
const templatesQuery = useNodeTemplatesQuery(() => props.workspaceId, () => props.nodeId)

const enableOverride = useCreateNodeWorkflowOverrideMutation()
const updateStatus = useUpdateWorkflowStatusMutation()
const removeOverride = useDeleteNodeWorkflowOverrideMutation()
const createTemplate = useCreateTemplateMutation()
const deleteTemplate = useDeleteTemplateMutation()

const effective = computed(() => effectiveQuery.data.value ?? null)
const sourceLabel = computed(() => formatWorkflowSourceLabel(effective.value))
const templates = computed(() => templatesQuery.data.value ?? [])

const edits = reactive<Record<string, { name: string; color: string }>>({})

function resetStatusEdits() {
  for (const s of effective.value?.statuses ?? []) {
    edits[s.id] = { name: s.name, color: s.color ?? '#64748b' }
  }
}

watch(
  () => effective.value?.statuses,
  () => {
    resetStatusEdits()
  },
  { immediate: true },
)

const dirtyStatusIds = computed(() => {
  if (!effective.value?.hasDirectOverride) return []
  return effective.value.statuses
    .filter((s) => {
      const draft = edits[s.id]
      if (!draft) return false
      return draft.name.trim() !== s.name || draft.color.trim().toLowerCase() !== (s.color ?? '#64748b').toLowerCase()
    })
    .map((s) => s.id)
})

const hasInvalidStatusName = computed(() =>
  dirtyStatusIds.value.some((id) => !edits[id]?.name.trim()),
)

const newTemplateName = ref('')
const newTemplatePriority = ref<TaskPriority>('medium')
const newTemplateDesc = ref('')
const newTemplateSubtasks = ref('')

const priorityOptions = PRIORITY_ORDER.map((value) => ({
  value,
  label: PRIORITY_META[value].label,
}))

const modalBusy = computed(
  () =>
    enableOverride.isPending.value ||
    batchSavingStatuses.value ||
    removeOverride.isPending.value ||
    createTemplate.isPending.value ||
    deleteTemplate.isPending.value,
)

function openModal() {
  activeTab.value = 'workflow'
  creatingTemplate.value = false
  migrationPreview.value = null
  resetStatusEdits()
  modalOpen.value = true
}

function startCreateTemplate() {
  newTemplateName.value = ''
  newTemplatePriority.value = 'medium'
  newTemplateDesc.value = ''
  newTemplateSubtasks.value = ''
  creatingTemplate.value = true
  void nextTick(() => templateNameInput.value?.focus())
}

function templateScopeBadge(templateNodeId: UUID | null | undefined): { label: string; cls: string } {
  if (!templateNodeId) {
    return { label: '空间全局', cls: 'bg-[var(--bg-surface-subtle)] text-[var(--text-muted)]' }
  }
  if (templateNodeId === props.nodeId) {
    return { label: '当前板块', cls: 'bg-[var(--accent-soft)] text-[var(--accent)] font-medium' }
  }
  return { label: '继承自祖先', cls: 'bg-amber-500/12 text-amber-600 dark:text-amber-400' }
}

async function handleEnableOverride() {
  try {
    await enableOverride.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.nodeId })
    migrationPreview.value = null
    store.pushToast(`已为「${props.nodeName}」开启独立工作流`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleBatchSaveStatuses() {
  if (!dirtyStatusIds.value.length || hasInvalidStatusName.value || batchSavingStatuses.value) return
  batchSavingStatuses.value = true
  try {
    for (const statusId of dirtyStatusIds.value) {
      const draft = edits[statusId]
      if (!draft || !draft.name.trim()) continue
      await updateStatus.mutateAsync({
        workspaceId: props.workspaceId,
        statusId,
        payload: { name: draft.name.trim(), color: draft.color.trim() },
      })
    }
    store.pushToast(`已保存 ${dirtyStatusIds.value.length} 项工作流状态变更`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    batchSavingStatuses.value = false
  }
}

async function handlePreviewRemoval() {
  previewLoading.value = true
  try {
    migrationPreview.value = await previewWorkflowMigration(props.workspaceId, props.nodeId)
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  } finally {
    previewLoading.value = false
  }
}

async function handleConfirmRemoveOverride() {
  try {
    await removeOverride.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.nodeId })
    migrationPreview.value = null
    store.pushToast('已移除独立工作流并按类别迁移任务状态', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleCreateNodeTemplate() {
  const name = newTemplateName.value.trim()
  if (!name || createTemplate.isPending.value) return
  const subtasks = newTemplateSubtasks.value
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
  try {
    await createTemplate.mutateAsync({
      workspaceId: props.workspaceId,
      args: [
        {
          nodeId: props.nodeId,
          name,
          defaultPriority: newTemplatePriority.value,
          descriptionTemplate: newTemplateDesc.value.trim() || null,
          subtaskTitles: subtasks,
        },
      ],
    })
    newTemplateName.value = ''
    newTemplateDesc.value = ''
    newTemplateSubtasks.value = ''
    creatingTemplate.value = false
    store.pushToast('已创建板块专属任务模板', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function onTemplateFormKeydown(event: KeyboardEvent) {
  if ((event.metaKey || event.ctrlKey) && event.key === 'Enter') {
    event.preventDefault()
    void handleCreateNodeTemplate()
  }
}

async function confirmDeleteTemplate() {
  const tpl = pendingDeleteTemplate.value
  if (!tpl || deleteTemplate.isPending.value) return
  try {
    await deleteTemplate.mutateAsync({ workspaceId: props.workspaceId, args: [tpl.id] })
    pendingDeleteTemplate.value = null
    store.pushToast(`已删除模板「${tpl.name}」`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <button
    type="button"
    class="inline-flex items-center gap-1.5 rounded-md border border-[var(--border-subtle)] bg-[var(--bg-surface-subtle)] px-2.5 py-1 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--accent)] hover:text-[var(--text-primary)]"
    title="查看或配置当前板块的工作流与专属任务模板"
    @click="openModal"
  >
    <GitBranch class="size-3.5 text-[var(--accent)]" />
    <span>{{ sourceLabel }}</span>
    <Settings2 class="size-3 opacity-70" />
  </button>

  <BaseModal
    :open="modalOpen"
    :busy="modalBusy"
    size="lg"
    :title="`工作流与模板 · ${nodeName}`"
    subtitle="按板块独立定制状态文案/配色与专属任务模板，固定 6 类语义保证知识图谱统计 100% 一致。"
    @close="modalOpen = false"
  >
    <div class="space-y-4 text-xs">
      <!-- Dual Tab Header -->
      <div class="flex items-center gap-1 border-b border-[var(--border-subtle)] pb-2" role="tablist" aria-label="板块工作流与模板配置">
        <button
          type="button"
          role="tab"
          :aria-selected="activeTab === 'workflow'"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium transition-colors"
          :class="activeTab === 'workflow'
            ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]'
            : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'workflow'"
        >
          <GitBranch class="size-3.5" />
          工作流状态
          <span
            v-if="dirtyStatusIds.length"
            class="rounded-full bg-[var(--accent)] px-1.5 py-0.2 font-mono text-[10px] text-white"
          >
            {{ dirtyStatusIds.length }}
          </span>
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="activeTab === 'templates'"
          class="inline-flex items-center gap-1.5 rounded-md px-3 py-1.5 text-xs font-medium transition-colors"
          :class="activeTab === 'templates'
            ? 'bg-[var(--bg-surface-active)] text-[var(--text-primary)]'
            : 'text-[var(--text-secondary)] hover:text-[var(--text-primary)]'"
          @click="activeTab = 'templates'"
        >
          <Layers class="size-3.5" />
          板块任务模板 ({{ templates.length }})
        </button>
      </div>

      <!-- Tab 1: Workflow Statuses -->
      <section v-if="activeTab === 'workflow'" class="space-y-3" role="tabpanel">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="flex items-center gap-2">
            <span class="font-medium text-[var(--text-primary)]">当前生效工作流</span>
            <span class="rounded bg-[var(--bg-surface)] px-2 py-0.5 text-[11px] text-[var(--text-secondary)]">
              {{ sourceLabel }}
            </span>
          </div>
          <div class="flex items-center gap-2">
            <button
              v-if="effective && !effective.hasDirectOverride"
              type="button"
              class="wb-button wb-primary"
              :disabled="enableOverride.isPending.value"
              @click="handleEnableOverride"
            >
              开启板块独立工作流
            </button>
            <button
              v-else-if="effective?.hasDirectOverride"
              type="button"
              class="wb-button text-rose-500 hover:text-rose-600"
              :disabled="previewLoading"
              @click="handlePreviewRemoval"
            >
              {{ previewLoading ? '正在计算迁移预览…' : '移除独立工作流…' }}
            </button>
          </div>
        </div>

        <!-- Migration Preview Confirmation Card -->
        <div
          v-if="migrationPreview"
          class="space-y-2.5 rounded-lg border border-amber-500/40 bg-amber-500/10 p-3 text-xs"
        >
          <div class="font-medium text-[var(--text-primary)]">
            移除前迁移预览：将影响 {{ migrationPreview.affectedTaskCount }} 条任务（回退目标：{{ migrationPreview.targetScopeNodeName ?? '空间默认工作流' }}）
          </div>
          <table class="w-full text-left text-[11px]">
            <thead>
              <tr class="border-b border-[var(--border-subtle)] text-[var(--text-muted)]">
                <th class="py-1">语义类别</th>
                <th class="py-1">当前状态</th>
                <th class="py-1">回退目标</th>
                <th class="py-1 text-right">任务数</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in migrationPreview.mappings" :key="row.category" class="border-b border-[var(--border-subtle)]/40">
                <td class="py-1">{{ row.category }}</td>
                <td class="py-1">{{ row.fromStatusName }}</td>
                <td class="py-1">{{ row.toStatusName }}</td>
                <td class="py-1 text-right font-mono">{{ row.taskCount }}</td>
              </tr>
            </tbody>
          </table>
          <div class="flex justify-end gap-2 pt-1">
            <button type="button" class="wb-button" @click="migrationPreview = null">取消</button>
            <button
              type="button"
              class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
              :disabled="removeOverride.isPending.value"
              @click="handleConfirmRemoveOverride"
            >
              {{ removeOverride.isPending.value ? '迁移中…' : '确认迁移并移除' }}
            </button>
          </div>
        </div>

        <!-- Status rows (no per-row save button) -->
        <div class="space-y-1.5">
          <div
            v-for="status in effective?.statuses ?? []"
            :key="status.id"
            class="flex items-center gap-2.5 rounded-md border px-2.5 py-1.5 transition-colors"
            :class="dirtyStatusIds.includes(status.id)
              ? 'border-[var(--accent)] bg-[var(--accent-soft)]/50'
              : 'border-[var(--border-subtle)] bg-[var(--bg-surface)]'"
          >
            <input
              v-if="effective?.hasDirectOverride && edits[status.id]"
              v-model="edits[status.id]!.color"
              type="color"
              :aria-label="`${status.name} 状态颜色`"
              class="h-6 w-7 shrink-0 cursor-pointer rounded border border-[var(--border-subtle)] bg-transparent p-0.5"
            />
            <span
              v-else
              class="size-3 shrink-0 rounded-full"
              :style="{ backgroundColor: status.color ?? '#64748b' }"
            />
            <input
              v-if="effective?.hasDirectOverride && edits[status.id]"
              v-model="edits[status.id]!.name"
              type="text"
              :aria-label="`${WORKFLOW_CATEGORY_LABELS[status.category]} 状态名称`"
              class="wb-field min-h-0! h-7 min-w-0 flex-1 py-0.5 text-xs"
            />
            <span v-else class="flex-1 text-xs font-medium text-[var(--text-primary)]">
              {{ status.name }}
            </span>
            <span class="shrink-0 text-[11px] text-[var(--text-muted)]">
              {{ WORKFLOW_CATEGORY_LABELS[status.category] }}
            </span>
          </div>
        </div>

        <!-- Unified Dirty Save / Reset Footer -->
        <div
          v-if="effective?.hasDirectOverride"
          class="flex items-center justify-between gap-2 border-t border-[var(--border-subtle)] pt-3"
        >
          <span class="text-[11px] text-[var(--text-muted)]">
            {{ dirtyStatusIds.length ? `已修改 ${dirtyStatusIds.length} 项状态，保存后立即生效` : '修改名称或颜色后可统一保存' }}
          </span>
          <div class="flex items-center gap-2">
            <button
              type="button"
              class="wb-button"
              :disabled="!dirtyStatusIds.length || batchSavingStatuses"
              @click="resetStatusEdits"
            >
              <RotateCcw class="size-3.5" /> 重置
            </button>
            <button
              type="button"
              class="wb-button wb-primary"
              :disabled="!dirtyStatusIds.length || hasInvalidStatusName || batchSavingStatuses"
              @click="handleBatchSaveStatuses"
            >
              <Save class="size-3.5" />
              {{ batchSavingStatuses ? '保存中…' : '保存更改' }}
            </button>
          </div>
        </div>
      </section>

      <!-- Tab 2: Node Templates -->
      <section v-else class="space-y-3" role="tabpanel">
        <!-- Focused Template Creator View -->
        <form
          v-if="creatingTemplate"
          class="space-y-3 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] p-3.5"
          @submit.prevent="handleCreateNodeTemplate"
          @keydown="onTemplateFormKeydown"
        >
          <div class="flex items-center justify-between gap-2">
            <button
              type="button"
              class="wb-button"
              :disabled="createTemplate.isPending.value"
              @click="creatingTemplate = false"
            >
              <ArrowLeft class="size-3.5" /> 返回模板列表
            </button>
            <span class="text-xs font-medium text-[var(--text-primary)]">新建本板块专属模板</span>
          </div>

          <div class="grid gap-3 sm:grid-cols-[1fr_auto]">
            <label class="block space-y-1">
              <span class="font-medium text-[var(--text-secondary)]">模板名称</span>
              <input
                ref="templateNameInput"
                v-model="newTemplateName"
                type="text"
                placeholder="例如：论文复现实验"
                class="wb-field w-full text-xs"
                required
              />
            </label>
            <div class="space-y-1">
              <span class="block font-medium text-[var(--text-secondary)]">默认优先级</span>
              <ChoiceMenu
                v-model="newTemplatePriority"
                label="默认优先级"
                :options="priorityOptions"
              />
            </div>
          </div>

          <label class="block space-y-1">
            <span class="font-medium text-[var(--text-secondary)]">可选 Markdown 正文模板</span>
            <textarea
              v-model="newTemplateDesc"
              rows="3"
              placeholder="例如：## 核心假设\n## 实验步骤\n## 复盘结论"
              class="wb-field w-full text-xs"
            />
          </label>

          <label class="block space-y-1">
            <span class="font-medium text-[var(--text-secondary)]">可选预设子任务（每行一条）</span>
            <textarea
              v-model="newTemplateSubtasks"
              rows="3"
              placeholder="精读原始论文&#10;复现基线指标&#10;撰写费曼复盘"
              class="wb-field w-full text-xs"
            />
          </label>

          <div class="flex items-center justify-between gap-2 pt-1">
            <span class="text-[11px] text-[var(--text-muted)]">支持 ⌘↵ / Ctrl+Enter 快速创建</span>
            <div class="flex items-center gap-2">
              <button
                type="button"
                class="wb-button"
                :disabled="createTemplate.isPending.value"
                @click="creatingTemplate = false"
              >
                取消
              </button>
              <button
                type="submit"
                class="wb-button wb-primary"
                :disabled="!newTemplateName.trim() || createTemplate.isPending.value"
              >
                <Plus class="size-3.5" />
                {{ createTemplate.isPending.value ? '保存中…' : '保存板块模板' }}
              </button>
            </div>
          </div>
        </form>

        <!-- Clean Inherited Template List View -->
        <template v-else>
          <div class="flex items-center justify-between gap-2">
            <span class="text-xs text-[var(--text-muted)]">
              按“当前板块 → 祖先板块 → 空间全局”就近继承，创建任务时可直接套用。
            </span>
            <button type="button" class="wb-button wb-primary shrink-0" @click="startCreateTemplate">
              <Plus class="size-3.5" /> 新建板块模板
            </button>
          </div>

          <div v-if="templates.length" class="max-h-72 space-y-1.5 overflow-y-auto">
            <div
              v-for="tpl in templates"
              :key="tpl.id"
              class="flex items-center justify-between gap-2 rounded-lg border border-[var(--border-subtle)] bg-[var(--bg-surface)] px-3 py-2 text-xs"
            >
              <div class="min-w-0 flex-1 space-y-0.5">
                <div class="flex items-center gap-1.5">
                  <span class="truncate font-medium text-[var(--text-primary)]">{{ tpl.name }}</span>
                  <span
                    class="shrink-0 rounded px-1.5 py-0.5 text-[10px]"
                    :class="templateScopeBadge(tpl.nodeId).cls"
                  >
                    {{ templateScopeBadge(tpl.nodeId).label }}
                  </span>
                </div>
                <div class="flex items-center gap-2 text-[11px] text-[var(--text-muted)]">
                  <span>优先级：{{ PRIORITY_META[tpl.defaultPriority].label }}</span>
                  <span v-if="tpl.subtaskTitles.length">· {{ tpl.subtaskTitles.length }} 条预设子任务</span>
                </div>
              </div>
              <button
                v-if="tpl.nodeId === nodeId"
                type="button"
                aria-label="删除此板块模板"
                class="rounded p-1 text-[var(--text-muted)] hover:text-rose-500"
                title="删除此板块模板"
                @click="pendingDeleteTemplate = tpl"
              >
                <Trash2 class="size-3.5" />
              </button>
            </div>
          </div>
          <p v-else class="rounded-lg border border-dashed border-[var(--border-subtle)] py-6 text-center text-xs text-[var(--text-muted)]">
            当前板块暂无可用模板。点击右上角「+ 新建板块模板」创建专属模板。
          </p>
        </template>
      </section>
    </div>
  </BaseModal>

  <!-- Delete Template Confirmation Modal -->
  <BaseModal
    :open="Boolean(pendingDeleteTemplate)"
    :busy="deleteTemplate.isPending.value"
    size="sm"
    title="删除板块任务模板"
    @close="pendingDeleteTemplate = null"
  >
    <div v-if="pendingDeleteTemplate" class="space-y-4 text-xs">
      <p class="leading-relaxed text-[var(--text-secondary)]">
        确定删除模板「<strong class="text-[var(--text-primary)]">{{ pendingDeleteTemplate.name }}</strong>」吗？
        <span class="mt-1 block text-[var(--text-muted)]">仅移除模板定义，不会影响已使用该模板创建的历史任务。</span>
      </p>
      <div class="flex justify-end gap-2">
        <button
          type="button"
          class="wb-button"
          :disabled="deleteTemplate.isPending.value"
          @click="pendingDeleteTemplate = null"
        >
          取消
        </button>
        <button
          type="button"
          class="rounded-md bg-rose-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
          :disabled="deleteTemplate.isPending.value"
          @click="confirmDeleteTemplate"
        >
          {{ deleteTemplate.isPending.value ? '删除中…' : '确认删除' }}
        </button>
      </div>
    </div>
  </BaseModal>
</template>
