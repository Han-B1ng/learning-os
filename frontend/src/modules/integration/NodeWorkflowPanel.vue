<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { GitBranch, Layers, Plus, Settings2, Trash2 } from 'lucide-vue-next'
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
import type { TaskPriority, UUID, WorkflowMigrationPreviewResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import { useWorkbenchStore } from '@/stores/workbench'
import {
  formatTemplateScopeLabel,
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
const migrationPreview = ref<WorkflowMigrationPreviewResponse | null>(null)
const previewLoading = ref(false)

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
watch(
  () => effective.value?.statuses,
  (list) => {
    for (const s of list ?? []) {
      edits[s.id] = { name: s.name, color: s.color ?? '#64748b' }
    }
  },
  { immediate: true },
)

const newTemplateName = ref('')
const newTemplatePriority = ref<TaskPriority>('medium')
const newTemplateDesc = ref('')
const newTemplateSubtasks = ref('')

async function handleEnableOverride() {
  try {
    await enableOverride.mutateAsync({ workspaceId: props.workspaceId, nodeId: props.nodeId })
    migrationPreview.value = null
    store.pushToast(`已为「${props.nodeName}」开启独立工作流`, 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleSaveStatus(statusId: UUID) {
  const draft = edits[statusId]
  if (!draft || !draft.name.trim()) return
  try {
    await updateStatus.mutateAsync({
      workspaceId: props.workspaceId,
      statusId,
      payload: { name: draft.name.trim(), color: draft.color.trim() },
    })
    store.pushToast('已更新工作流状态', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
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
  if (!name) return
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
    store.pushToast('已创建板块专属任务模板', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleDeleteTemplate(templateId: UUID) {
  try {
    await deleteTemplate.mutateAsync({ workspaceId: props.workspaceId, args: [templateId] })
    store.pushToast('已删除模板', 'success')
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <button
    type="button"
    class="inline-flex items-center gap-1.5 rounded-md border border-[var(--border)] bg-[var(--bg-subtle)] px-2.5 py-1 text-xs font-medium text-[var(--text-secondary)] hover:border-[var(--accent)] hover:text-[var(--text-primary)]"
    title="查看或配置当前板块的工作流与专属任务模板"
    @click="modalOpen = true"
  >
    <GitBranch class="size-3.5 text-[var(--accent)]" />
    <span>{{ sourceLabel }}</span>
    <Settings2 class="size-3 opacity-70" />
  </button>

  <BaseModal :open="modalOpen" :title="`工作流与模板 · ${nodeName}`" @close="modalOpen = false">
    <div class="space-y-5 text-sm">
      <section class="space-y-3">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="flex items-center gap-2">
            <span class="font-medium text-[var(--text-primary)]">当前生效工作流</span>
            <span class="rounded bg-[var(--bg-subtle)] px-2 py-0.5 text-xs text-[var(--text-secondary)]">
              {{ sourceLabel }}
            </span>
          </div>
          <div class="flex items-center gap-2">
            <button
              v-if="effective && !effective.hasDirectOverride"
              type="button"
              class="los-btn-primary text-xs"
              :disabled="enableOverride.isPending.value"
              @click="handleEnableOverride"
            >
              开启板块独立工作流
            </button>
            <button
              v-else-if="effective?.hasDirectOverride"
              type="button"
              class="los-btn-ghost text-xs text-rose-500"
              :disabled="previewLoading"
              @click="handlePreviewRemoval"
            >
              移除独立工作流…
            </button>
          </div>
        </div>

        <p class="text-xs text-[var(--text-muted)]">
          状态名称与颜色可按板块自定义；固定 6 类语义类别保持不变，确保知识图谱五色统计 100% 一致。
        </p>

        <div class="space-y-2">
          <div
            v-for="status in effective?.statuses ?? []"
            :key="status.id"
            class="flex items-center gap-2 rounded-md border border-[var(--border)] bg-[var(--bg-subtle)]/50 px-2.5 py-1.5"
          >
            <input
              v-if="effective?.hasDirectOverride && edits[status.id]"
              v-model="edits[status.id]!.color"
              type="color"
              class="h-6 w-7 cursor-pointer rounded border border-[var(--border)] bg-transparent p-0.5"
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
              class="min-w-0 flex-1 rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2 py-1 text-xs"
            />
            <span v-else class="flex-1 text-xs font-medium text-[var(--text-primary)]">
              {{ status.name }}
            </span>
            <span class="text-[11px] text-[var(--text-muted)]">
              {{ WORKFLOW_CATEGORY_LABELS[status.category] }}
            </span>
            <button
              v-if="effective?.hasDirectOverride"
              type="button"
              class="los-btn-ghost px-2 py-1 text-xs"
              :disabled="updateStatus.isPending.value"
              @click="handleSaveStatus(status.id)"
            >
              保存
            </button>
          </div>
        </div>

        <div
          v-if="migrationPreview"
          class="space-y-2 rounded-md border border-amber-500/40 bg-amber-500/10 p-3 text-xs"
        >
          <div class="font-medium text-[var(--text-primary)]">
            移除前迁移预览：将影响 {{ migrationPreview.affectedTaskCount }} 条任务（目标：{{ migrationPreview.targetScopeNodeName ?? '空间默认工作流' }}）
          </div>
          <table class="w-full text-left text-[11px]">
            <thead>
              <tr class="border-b border-[var(--border)] text-[var(--text-muted)]">
                <th class="py-1">语义类别</th>
                <th class="py-1">当前状态</th>
                <th class="py-1">回退目标</th>
                <th class="py-1 text-right">任务数</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in migrationPreview.mappings" :key="row.category" class="border-b border-[var(--border)]/40">
                <td class="py-1">{{ row.category }}</td>
                <td class="py-1">{{ row.fromStatusName }}</td>
                <td class="py-1">{{ row.toStatusName }}</td>
                <td class="py-1 text-right">{{ row.taskCount }}</td>
              </tr>
            </tbody>
          </table>
          <div class="flex justify-end gap-2 pt-1">
            <button type="button" class="los-btn-ghost text-xs" @click="migrationPreview = null">取消</button>
            <button
              type="button"
              class="rounded bg-rose-600 px-3 py-1 text-xs font-medium text-white hover:bg-rose-700"
              :disabled="removeOverride.isPending.value"
              @click="handleConfirmRemoveOverride"
            >
              确认迁移并移除
            </button>
          </div>
        </div>
      </section>

      <section class="space-y-3 border-t border-[var(--border)] pt-4">
        <div class="flex items-center gap-2 font-medium text-[var(--text-primary)]">
          <Layers class="size-4 text-[var(--accent)]" />
          <span>就近继承任务模板（{{ templates.length }}）</span>
        </div>

        <div class="max-h-44 space-y-1.5 overflow-y-auto">
          <div
            v-for="tpl in templates"
            :key="tpl.id"
            class="flex items-center justify-between gap-2 rounded border border-[var(--border)] px-2.5 py-1.5 text-xs"
          >
            <div class="min-w-0 flex-1">
              <div class="flex items-center gap-1.5">
                <span class="truncate font-medium text-[var(--text-primary)]">{{ tpl.name }}</span>
                <span class="rounded bg-[var(--bg-subtle)] px-1.5 py-0.5 text-[10px] text-[var(--text-muted)]">
                  {{ formatTemplateScopeLabel(tpl.nodeId, nodeId) }}
                </span>
              </div>
            </div>
            <button
              v-if="tpl.nodeId === nodeId"
              type="button"
              class="text-[var(--text-muted)] hover:text-rose-500"
              title="删除此板块模板"
              @click="handleDeleteTemplate(tpl.id)"
            >
              <Trash2 class="size-3.5" />
            </button>
          </div>
        </div>

        <form class="space-y-2 rounded-md border border-[var(--border)] bg-[var(--bg-subtle)]/40 p-3" @submit.prevent="handleCreateNodeTemplate">
          <div class="text-xs font-medium text-[var(--text-primary)]">新建本板块专属模板</div>
          <div class="flex gap-2">
            <input
              v-model="newTemplateName"
              type="text"
              placeholder="模板名称（如：论文复现实验）"
              class="flex-1 rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2 py-1 text-xs"
              required
            />
            <select
              v-model="newTemplatePriority"
              class="rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2 py-1 text-xs"
            >
              <option value="none">无优先级</option>
              <option value="low">低</option>
              <option value="medium">中</option>
              <option value="high">高</option>
              <option value="urgent">紧急</option>
            </select>
          </div>
          <textarea
            v-model="newTemplateDesc"
            rows="2"
            placeholder="可选 Markdown 正文模板"
            class="w-full rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2 py-1 text-xs"
          />
          <textarea
            v-model="newTemplateSubtasks"
            rows="2"
            placeholder="可选预设子任务（每行一条）"
            class="w-full rounded border border-[var(--border)] bg-[var(--bg-surface)] px-2 py-1 text-xs"
          />
          <div class="flex justify-end">
            <button type="submit" class="los-btn-primary inline-flex items-center gap-1 text-xs" :disabled="createTemplate.isPending.value">
              <Plus class="size-3.5" /> 保存板块模板
            </button>
          </div>
        </form>
      </section>
    </div>
  </BaseModal>
</template>
