<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import { useCreateViewMutation, useWorkflowStatusesQuery } from '@/api/queries'
import BaseModal from '@/components/BaseModal.vue'
import { buildSavedViewConfig, DEFAULT_TASK_FILTERS, type TaskDisplayMode, type TaskGroupBy } from '@/modules/tasks/taskGrouping'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import SavedViewFields from './SavedViewFields.vue'

const props = defineProps<{ workspaceId: string; nodes: FlatTreeOption[] }>()
const open = defineModel<boolean>({ required: true })
const router = useRouter()
const statuses = useWorkflowStatusesQuery(computed(() => open.value ? props.workspaceId : null))
const create = useCreateViewMutation()
const name = ref('')
const icon = ref<string | null>('indigo:layers')
const filters = ref({ ...DEFAULT_TASK_FILTERS })
const groupBy = ref<TaskGroupBy>('status')
const mode = ref<TaskDisplayMode>('list')
const error = ref('')
watch(open, (visible) => {
  if (!visible) return
  name.value = ''
  icon.value = 'indigo:layers'
  filters.value = { ...DEFAULT_TASK_FILTERS }
  mode.value = 'list'
  groupBy.value = 'status'
  error.value = ''
})
async function submit() {
  if (!name.value.trim() || create.isPending.value) return
  error.value = ''
  try {
    const view = await create.mutateAsync({
      workspaceId: props.workspaceId,
      args: [{ name: name.value.trim(), icon: icon.value, ...buildSavedViewConfig(filters.value, groupBy.value, mode.value) }],
    })
    open.value = false
    void router.push({ name: 'saved-view', params: { viewId: view.id } })
  } catch (err) {
    error.value = normalizeApiError(err).message
  }
}
</script>

<template>
  <BaseModal :open="open" :busy="create.isPending.value" title="新建自定义视图" @close="open = false">
    <form class="grid gap-3" @submit.prevent="submit">
      <SavedViewFields v-model:name="name" v-model:icon="icon" v-model:filters="filters" v-model:group-by="groupBy"
        v-model:mode="mode" :nodes="nodes" :statuses="statuses.data.value ?? []" />
      <p v-if="error" class="wb-error" role="alert">{{ error }}</p>
      <button type="submit" class="wb-button wb-primary justify-self-end" :disabled="!name.trim() || create.isPending.value">创建视图</button>
    </form>
  </BaseModal>
</template>
