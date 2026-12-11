<script setup lang="ts">
import { ref, watch } from 'vue'
import { normalizeApiError } from '@/api/client'
import { useCreateWorkspaceMutation } from '@/api/queries'
import type { WorkspaceResponse } from '@/api/types'
import BaseModal from '@/components/BaseModal.vue'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{
  close: []
  created: [workspace: WorkspaceResponse]
}>()

const create = useCreateWorkspaceMutation()
const name = ref('')
const prefix = ref('')
const problem = ref('')
const busy = create.isPending

watch(() => props.open, (isOpen) => {
  if (isOpen) {
    name.value = ''
    prefix.value = ''
    problem.value = ''
  }
})

async function submit() {
  if (busy.value || !props.open || !name.value.trim()) return
  problem.value = ''
  try {
    const workspace = await create.mutateAsync({
      name: name.value.trim(),
      issuePrefix: prefix.value.trim().toUpperCase() || undefined,
    })
    emit('created', workspace)
    emit('close')
  } catch (error) {
    problem.value = normalizeApiError(error).message
  }
}
</script>

<template>
  <BaseModal :open="open" :busy="busy" title="新建学习空间" @close="emit('close')">
    <form class="grid gap-3" @submit.prevent="submit">
      <label class="grid gap-1">
        空间名称
        <input v-model="name" autofocus class="wb-field" required maxlength="120" />
      </label>
      <label class="grid gap-1">
        任务编号前缀
        <input
          v-model="prefix"
          class="wb-field font-mono uppercase"
          pattern="[A-Za-z0-9]{2,12}"
          maxlength="12"
          placeholder="LOS"
        />
      </label>
      <p v-if="problem" role="alert" class="wb-error">{{ problem }}</p>
      <button class="wb-button wb-primary justify-self-end" :disabled="busy || !name.trim()" type="submit">
        创建空间
      </button>
    </form>
  </BaseModal>
</template>
