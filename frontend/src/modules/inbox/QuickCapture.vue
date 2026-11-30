<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowLeft, Settings2, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import {
  useCaptureInboxMutation, useCreateTaskFromTemplateMutation, useCreateTaskMutation,
  useCreateTemplateMutation, useDeleteTemplateMutation, useTemplatesQuery, useUpdateTaskMutation,
} from '@/api/queries'
import type { TaskDetailResponse, TaskTemplateView, UUID } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{
  open: boolean
  workspaceId: UUID
  nodes: FlatTreeOption[]
  initialNodeId?: UUID
}>()
const emit = defineEmits<{ close: [] }>()

const store = useWorkbenchStore()
const templates = useTemplatesQuery(() => props.open ? props.workspaceId : null)
const capture = useCaptureInboxMutation()
const create = useCreateTaskMutation()
const fromTemplate = useCreateTaskFromTemplateMutation()
const update = useUpdateTaskMutation()
const createTemplate = useCreateTemplateMutation()
const deleteTemplate = useDeleteTemplateMutation()

const title = ref('')
const description = ref('')
const nodeId = ref('')
const templateId = ref('')
const manage = ref(false)
const templateName = ref('')
const templateDescription = ref('')
const subtaskTitles = ref('')
const removeTarget = ref<TaskTemplateView | null>(null)
const created = ref<TaskDetailResponse | null>(null)
const error = ref('')
const busy = computed(() =>
  capture.isPending.value || create.isPending.value || fromTemplate.isPending.value
  || update.isPending.value || createTemplate.isPending.value || deleteTemplate.isPending.value,
)
const selectedTemplate = computed(() => templates.data.value?.find((template) => template.id === templateId.value))
const requiresNode = computed(() => !!selectedTemplate.value?.subtaskTitles.length && !nodeId.value)
const canSubmit = computed(() => !busy.value && !requiresNode.value && !!(title.value.trim() || selectedTemplate.value || created.value))

watch(() => props.open, (open) => {
  if (!open) return
  title.value = ''
  description.value = ''
  nodeId.value = props.initialNodeId ?? ''
  templateId.value = ''
  manage.value = false
  removeTarget.value = null
  created.value = null
  error.value = ''
})

function toggleTemplate(template: TaskTemplateView) {
  const next = templateId.value === template.id ? '' : template.id
  if (!description.value || description.value === selectedTemplate.value?.descriptionTemplate) {
    description.value = next ? template.descriptionTemplate ?? '' : ''
  }
  templateId.value = next
}

function setManage(open: boolean) {
  manage.value = open
  removeTarget.value = null
  error.value = ''
}

async function saveTemplate(name: string, preset?: string) {
  if (busy.value || !name.trim()) return
  error.value = ''
  try {
    const template = await createTemplate.mutateAsync({
      workspaceId: props.workspaceId,
      args: [{
        name: name.trim(),
        descriptionTemplate: preset ?? (templateDescription.value.trim() || undefined),
        subtaskTitles: preset ? [] : subtaskTitles.value.split('\n').map((line) => line.trim()).filter(Boolean),
      }],
    })
    templateName.value = ''
    templateDescription.value = ''
    subtaskTitles.value = ''
    toggleTemplate(template)
    setManage(false)
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}

async function removeTemplate() {
  const target = removeTarget.value
  if (!target || busy.value) return
  error.value = ''
  try {
    await deleteTemplate.mutateAsync({ workspaceId: props.workspaceId, args: [target.id] })
    if (templateId.value === target.id) templateId.value = ''
    removeTarget.value = null
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}

async function submit() {
  if (!canSubmit.value) return
  if (nodeId.value && !props.nodes.some((row) => row.id === nodeId.value)) {
    error.value = '目标板块已不可用，请重新选择。'
    return
  }
  const workspaceId = props.workspaceId
  const fields = { title: title.value.trim(), description: description.value.trim() }
  error.value = ''
  try {
    if (selectedTemplate.value || created.value) {
      const task = created.value ?? await fromTemplate.mutateAsync({
        workspaceId,
        args: [{ templateId: selectedTemplate.value!.id, title: fields.title || undefined, nodeId: nodeId.value || undefined }],
      })
      created.value = task
      if (fields.description !== (task.description ?? '')) {
        await update.mutateAsync({
          workspaceId, taskId: task.id, payload: { version: task.version, description: fields.description },
        })
      }
    } else if (nodeId.value) {
      await create.mutateAsync({ workspaceId, payload: { ...fields, nodeId: nodeId.value } })
    } else {
      await capture.mutateAsync({ workspaceId, payload: fields })
    }
    store.pushToast(nodeId.value ? '已新建板块任务' : '已存入收件箱', 'success')
    emit('close')
  } catch (problem) {
    const message = normalizeApiError(problem).message
    error.value = created.value ? `任务 ${created.value.identifier} 已创建，描述保存失败。 ${message}` : message
  }
}

function submitOnEnter(event: KeyboardEvent) {
  if (event.isComposing || event.shiftKey) return
  event.preventDefault()
  void submit()
}

const presets = [
  { name: '精读资料', description: '资料链接：\n关键观点：\n待验证的问题：' },
  { name: '动手实验', description: '实验目标：\n操作与观察：\n结果和结论：' },
  { name: '概念费曼复述', description: '用自己的话解释：\n卡住的地方：\n例子或类比：' },
]
</script>

<template>
  <BaseModal :open="open" :busy="busy" :title="manage ? '学习模板' : '快速新建'" class="capture-dialog" @close="emit('close')">
    <template v-if="manage">
      <button type="button" class="wb-button" :disabled="busy" @click="setManage(false)"><ArrowLeft class="size-4" /> 返回快速新建</button>
      <div v-if="templates.isLoading.value" class="mt-3" role="status">加载模板…</div>
      <button v-else-if="templates.isError.value" type="button" class="wb-button mt-3" @click="templates.refetch()">重新加载模板</button>
      <ul v-else class="my-3 max-h-36 overflow-auto">
        <li v-for="template in templates.data.value" :key="template.id" class="wb-row">
          <span class="min-w-0 flex-1 truncate">{{ template.name }}</span>
          <button type="button" class="wb-icon" :aria-label="`删除模板${template.name}`" :disabled="busy" @click="removeTarget = template"><Trash2 class="size-4" /></button>
        </li>
      </ul>
      <div v-if="removeTarget" class="mb-3 flex items-center gap-2">
        <span class="mr-auto">删除模板「{{ removeTarget.name }}」？</span>
        <button type="button" class="wb-button" :disabled="busy" @click="removeTarget = null">取消</button>
        <button type="button" class="wb-button wb-primary" :disabled="busy" @click="removeTemplate">删除</button>
      </div>
      <div class="mb-3 flex flex-wrap gap-2">
        <button v-for="preset in presets.filter((item) => !templates.data.value?.some((template) => template.name === item.name))" :key="preset.name" type="button" class="wb-button" :disabled="busy || !templates.isSuccess.value" @click="saveTemplate(preset.name, preset.description)">
          ＋ {{ preset.name }}
        </button>
      </div>
      <form class="grid gap-2" @submit.prevent="saveTemplate(templateName)">
        <input v-model="templateName" class="wb-field" required maxlength="120" aria-label="模板名称" placeholder="模板名称" />
        <textarea v-model="templateDescription" class="wb-field" rows="2" aria-label="预填描述" placeholder="预填描述" />
        <textarea v-model="subtaskTitles" class="wb-field" rows="2" aria-label="子任务（每行一项）" placeholder="子任务（每行一项）" />
        <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="busy || !templateName.trim()">新建并使用模板</button>
      </form>
    </template>
    <form v-else class="grid gap-3" @submit.prevent="submit">
      <div class="capture-fields">
        <input v-model="title" class="wb-field w-full" maxlength="300" :readonly="!!created" autofocus placeholder="输入想法或任务标题…" aria-label="任务标题" @keydown.enter="submitOnEnter" />
        <textarea v-model="description" class="wb-field w-full" rows="2" placeholder="描述（可选）" aria-label="任务描述" @keydown.enter="submitOnEnter" />
      </div>
      <div class="border-t border-[var(--border-subtle)] pt-2">
        <div class="flex items-center justify-between">
          <span class="font-medium">套用学习模板</span>
          <button type="button" class="wb-button" :disabled="busy || !!created" @click="setManage(true)"><Settings2 class="size-3.5" /> 管理模板</button>
        </div>
        <div class="mt-1 flex max-h-28 flex-wrap gap-2 overflow-auto">
          <button
            v-for="template in templates.data.value"
            :key="template.id"
            type="button"
            class="wb-button"
            :aria-pressed="template.id === templateId"
            :disabled="busy || !!created"
            @click="toggleTemplate(template)"
          >{{ template.name }}</button>
          <span v-if="templates.isLoading.value" role="status" class="text-[var(--text-muted)]">加载中…</span>
          <button v-else-if="templates.isError.value" type="button" class="wb-button" @click="templates.refetch()">重新加载模板</button>
          <span v-else-if="!templates.data.value?.length" class="text-xs text-[var(--text-muted)]">可在管理模板中添加预设。</span>
        </div>
      </div>
      <label class="flex items-center gap-3">
        <span class="shrink-0 text-xs text-[var(--text-secondary)]">存入</span>
        <select v-model="nodeId" class="wb-field min-w-0 flex-1" :disabled="!!created">
          <option value="">收件箱</option>
          <option v-for="row in nodes" :key="row.id" :value="row.id">{{ row.pathLabel }}</option>
        </select>
      </label>
      <p v-if="requiresNode" class="text-xs text-[var(--text-secondary)]">该模板包含子任务，请选择一个知识板块。</p>
      <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="!canSubmit">
        {{ created ? '重试保存描述' : nodeId ? 'Enter 新建板块任务' : 'Enter 存入收件箱' }}
      </button>
    </form>
    <p v-if="error" class="wb-error mt-3" role="alert">{{ error }}</p>
  </BaseModal>
</template>
