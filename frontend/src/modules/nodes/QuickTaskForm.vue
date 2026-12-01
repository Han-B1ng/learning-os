<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { normalizeApiError } from '@/api/client'
import { useCreateTaskFromTemplateMutation, useCreateTaskMutation, useTemplatesQuery } from '@/api/queries'
import type { UUID } from '@/api/types'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'

const props = defineProps<{ workspaceId: UUID; targetNodeId?: UUID; statusId?: UUID; nodes?: FlatTreeOption[] }>()
const emit = defineEmits<{ created: [id: UUID]; cancel: [] }>()
const title = ref('')
const titleInput = ref<HTMLInputElement>()
const nodeId = ref('')
const templateId = ref('')
const error = ref('')
const templates = useTemplatesQuery(() => props.workspaceId)
const createTask = useCreateTaskMutation()
const createFromTemplate = useCreateTaskFromTemplateMutation()
const selectedTemplate = computed(() => templates.data.value?.find((item) => item.id === templateId.value))
const targetNode = computed(() => props.targetNodeId ?? (nodeId.value || undefined))
const busy = computed(() => createTask.isPending.value || createFromTemplate.isPending.value)
const canSubmit = computed(() => !!targetNode.value && !busy.value && (!!title.value.trim() || !!selectedTemplate.value))

onMounted(() => titleInput.value?.focus())

async function submit() {
  if (!canSubmit.value) return
  const base = { nodeId: targetNode.value, statusId: props.statusId }
  const name = title.value.trim()
  error.value = ''
  try {
    const task = selectedTemplate.value
      ? await createFromTemplate.mutateAsync({
        workspaceId: props.workspaceId, args: [{ ...base, templateId: selectedTemplate.value.id, title: name || undefined }],
      })
      : await createTask.mutateAsync({ workspaceId: props.workspaceId, payload: { ...base, title: name } })
    emit('created', task.id)
  } catch (problem) {
    error.value = normalizeApiError(problem).message
  }
}
</script>

<template>
  <form class="quick-create-bar quick-task" @submit.prevent="submit" @keydown.esc.prevent="!busy && emit('cancel')">
    <input ref="titleInput" v-model="title" class="wb-field quick-task-title" maxlength="300" aria-label="新建任务标题"
      :placeholder="selectedTemplate?.name ?? '输入任务标题…'" />
    <ChoiceMenu v-if="!targetNodeId" v-model="nodeId" label="目标板块"
      :options="[{ value: '', label: '选择板块' }, ...(nodes ?? []).map((item) => ({ value: item.id, label: item.pathLabel }))]" />
    <ChoiceMenu v-if="templates.data.value?.length" v-model="templateId" label="任务模板"
      :options="[{ value: '', label: '不使用模板' }, ...templates.data.value.map((item) => ({ value: item.id, label: item.name }))]" />
    <button type="submit" class="wb-button wb-outlined" :disabled="!canSubmit">{{ busy ? '创建中…' : '创建' }}</button>
    <button type="button" class="wb-button" :disabled="busy" @click="emit('cancel')">取消</button>
    <p v-if="error" class="wb-error w-full" role="alert">{{ error }}</p>
  </form>
</template>

<style scoped>
.quick-task { flex-wrap: wrap; }
.quick-task-title { flex: 1 1 150px; min-width: 0; }
</style>
