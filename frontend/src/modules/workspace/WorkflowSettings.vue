<script setup lang="ts">
import { computed, ref } from 'vue'
import { Plus, Trash2 } from 'lucide-vue-next'
import { normalizeApiError } from '@/api/client'
import { useCreateTemplateMutation, useDeleteTemplateMutation, useTemplatesQuery, useWorkflowStatusesQuery } from '@/api/queries'
import type { TaskPriority, TaskTemplateView } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import { PRIORITY_META, PRIORITY_ORDER, sortStatusesForDisplay, statusCategoryColorVar } from '@/modules/tasks/taskGrouping'
import { useWorkbenchStore } from '@/stores/workbench'

const props = defineProps<{ workspaceId: string }>()
const store = useWorkbenchStore()
const statuses = useWorkflowStatusesQuery(() => props.workspaceId)
const templates = useTemplatesQuery(() => props.workspaceId)
const create = useCreateTemplateMutation()
const remove = useDeleteTemplateMutation()
const workflow = computed(() => sortStatusesForDisplay(statuses.data.value ?? [], 'board'))
const categories = { backlog: '待归类', todo: '未开始', in_progress: '进行中', review: '待验收', done: '已完成', canceled: '已取消' } as const
const creating = ref(false)
const target = ref<TaskTemplateView | null>(null)
const name = ref('')
const description = ref('')
const subtasks = ref('')
const priority = ref<TaskPriority>('none')
const error = ref('')

function start() {
  name.value = ''
  description.value = ''
  subtasks.value = ''
  priority.value = 'none'
  error.value = ''
  creating.value = true
}

async function submit() {
  if (!name.value.trim() || create.isPending.value) return
  error.value = ''
  try {
    await create.mutateAsync({
      workspaceId: props.workspaceId,
      args: [{
        name: name.value.trim(),
        defaultPriority: priority.value,
        descriptionTemplate: description.value.trim() || null,
        subtaskTitles: subtasks.value.split('\n').map(title => title.trim()).filter(Boolean),
      }],
    })
    creating.value = false
    store.pushToast('已创建学习任务模板', 'success')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}

async function removeTemplate() {
  if (!target.value || remove.isPending.value) return
  error.value = ''
  try {
    await remove.mutateAsync({ workspaceId: props.workspaceId, args: [target.value.id] })
    target.value = null
    store.pushToast('已删除模板', 'success')
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <section class="los-setting-card">
    <h2>工作流状态</h2>
    <p v-if="statuses.isPending.value" role="status">正在加载状态…</p>
    <div v-else-if="statuses.isError.value" role="alert">状态加载失败 <button type="button" class="wb-button" @click="statuses.refetch()">重试</button></div>
    <template v-else>
      <table class="los-settings-table">
        <thead><tr><th scope="col">空间状态</th><th scope="col">系统语义</th></tr></thead>
        <tbody>
          <tr v-for="status in workflow" :key="status.id">
            <td><span class="status-dot mr-2" :style="{ backgroundColor: statusCategoryColorVar(status.category) }" />{{ status.name }}
              <span v-if="status.isDefault" class="wb-badge ml-1">默认</span></td>
            <td>{{ categories[status.category] }}</td>
          </tr>
        </tbody>
      </table>
      <p class="los-muted flex items-center gap-2"><span class="status-dot" style="background:var(--status-purple)" /> 紫色表示板块部分完成。</p>
    </template>
  </section>
  <section class="los-setting-card">
    <header class="flex flex-wrap items-center justify-between gap-2">
      <h2>学习任务模板</h2>
      <button type="button" class="wb-button wb-outlined" @click="start"><Plus class="size-4" /> 新建模板</button>
    </header>
    <p v-if="templates.isPending.value" role="status">正在加载模板…</p>
    <div v-else-if="templates.isError.value" role="alert">模板加载失败 <button type="button" class="wb-button" @click="templates.refetch()">重试</button></div>
    <p v-else-if="!templates.data.value?.length" class="los-muted">尚无模板</p>
    <ul v-else class="los-settings-rows">
      <li v-for="template in templates.data.value" :key="template.id">
        <div class="min-w-0 flex-1">
          <strong class="break-words">{{ template.name }}</strong>
          <p class="los-muted">{{ PRIORITY_META[template.defaultPriority].label }} · {{ template.subtaskTitles.length }} 项预设子任务</p>
        </div>
        <button type="button" class="wb-icon wb-error" :aria-label="`删除模板 ${template.name}`" @click="target = template; error = ''"><Trash2 class="size-4" /></button>
      </li>
    </ul>
  </section>
  <BaseModal :open="creating" :busy="create.isPending.value" title="新建学习任务模板" @close="creating = false">
    <form class="grid gap-3" @submit.prevent="submit">
      <label class="los-field">模板名称<input v-model="name" class="wb-field" required maxlength="120" autofocus /></label>
      <ChoiceMenu v-model="priority" label="默认优先级" :options="PRIORITY_ORDER.map(value => ({ value, label: PRIORITY_META[value].label }))" />
      <label class="los-field">Markdown 描述模板<textarea v-model="description" class="wb-field" rows="4" /></label>
      <label class="los-field">预设子任务<textarea v-model="subtasks" class="wb-field" rows="4" placeholder="每行一项" /></label>
      <p v-if="error" class="wb-error" role="alert">{{ error }}</p>
      <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="!name.trim() || create.isPending.value">创建模板</button>
    </form>
  </BaseModal>
  <BaseModal :open="Boolean(target)" :busy="remove.isPending.value" title="删除任务模板" @close="target = null">
    <p>确定删除「{{ target?.name }}」？</p>
    <p v-if="error" class="wb-error" role="alert">{{ error }}</p>
    <div class="mt-3 flex justify-end gap-2">
      <button type="button" class="wb-button" @click="target = null">取消</button>
      <button type="button" class="wb-button wb-outlined wb-error" :disabled="remove.isPending.value" @click="removeTemplate">删除模板</button>
    </div>
  </BaseModal>
</template>
