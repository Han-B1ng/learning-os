<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { normalizeApiError } from '@/api/client'
import AnchoredPopover from './AnchoredPopover.vue'
import { inferResourceUrl, type ResourceDraft } from './resourceUrl'

const props = withDefaults(defineProps<{
  label?: string
  triggerClass?: string
  disabled?: boolean
  save: (draft: ResourceDraft) => Promise<void>
}>(), { label: '添加资料' })
const popover = ref<InstanceType<typeof AnchoredPopover>>()
const urlInput = ref<HTMLInputElement>()
const url = ref('')
const title = ref('')
const type = ref<ResourceDraft['resourceType']>('link')
const changedTitle = ref(false)
const changedType = ref(false)
const pending = ref(false)
const error = ref('')

function start() {
  url.value = ''
  title.value = ''
  type.value = 'link'
  changedTitle.value = false
  changedType.value = false
  error.value = ''
  urlInput.value?.focus()
}

function updateUrl(event: Event) {
  url.value = (event.target as HTMLInputElement).value
  error.value = ''
  const suggested = inferResourceUrl(url.value)
  if (!changedTitle.value) title.value = suggested?.title ?? ''
  if (!changedType.value) type.value = suggested?.resourceType ?? 'link'
}

async function submit() {
  if (pending.value || props.disabled) return
  const parsed = inferResourceUrl(url.value)
  if (!parsed) {
    error.value = '请输入有效的 HTTP 或 HTTPS 链接'
    urlInput.value?.focus()
    return
  }
  if (!title.value.trim()) {
    error.value = '请输入资料标题'
    return
  }
  pending.value = true
  error.value = ''
  try {
    await props.save({ url: parsed.url, title: title.value.trim(), resourceType: type.value })
  } catch (err) {
    error.value = normalizeApiError(err).message
    return
  } finally {
    pending.value = false
  }
  await nextTick()
  popover.value?.close(true)
}

function submitFromField(event: KeyboardEvent) {
  if (event.isComposing) return
  event.preventDefault()
  void submit()
}

defineExpose({ open: () => popover.value?.open() })
</script>

<template>
  <AnchoredPopover ref="popover" :label="label" :disabled="disabled || pending" :trigger-class="triggerClass"
    :width="342" role="dialog" @opened="start">
    <template #trigger><slot>{{ label }}</slot></template>
    <form class="quick-resource" novalidate @submit.prevent="submit">
      <label>
        链接地址
        <input ref="urlInput" :value="url" type="url" class="wb-field" placeholder="粘贴链接 https://…"
          maxlength="2048" required @input="updateUrl" @keydown.enter="submitFromField" />
      </label>
      <div class="quick-resource-details">
        <label>
          资料标题
          <input v-model="title" class="wb-field" maxlength="200" required
            @input="changedTitle = true" @keydown.enter="submitFromField" />
        </label>
        <div class="quick-resource-types" role="group" aria-label="资料类型">
          <button type="button" :aria-pressed="type === 'link'" @click="type = 'link'; changedType = true">外部链接</button>
          <button type="button" :aria-pressed="type === 'note'" @click="type = 'note'; changedType = true">笔记</button>
        </div>
      </div>
      <p v-if="error" class="wb-error" role="alert">{{ error }}</p>
      <div class="quick-resource-actions">
        <button type="button" class="wb-button" @click="popover?.close(true)">取消</button>
        <button type="submit" class="wb-button wb-primary" :disabled="pending">{{ pending ? '保存中…' : '保存' }}</button>
      </div>
    </form>
  </AnchoredPopover>
</template>

<style scoped>
.quick-resource { display: grid; gap: 9px; padding: 5px; font-size: 12px; }
.quick-resource label { display: grid; gap: 4px; min-width: 0; color: var(--text-secondary); }
.quick-resource input { min-width: 0; width: 100%; }
.quick-resource-details { display: flex; flex-wrap: wrap; align-items: end; gap: 6px; }
.quick-resource-details label { flex: 1 1 110px; }
.quick-resource-types { display: inline-flex; padding: 2px; border: 1px solid var(--border-subtle); border-radius: 6px; }
.quick-resource-types button { padding: 3px 6px; border-radius: 4px; color: var(--text-secondary); }
.quick-resource-types button[aria-pressed='true'] { color: var(--text-primary); background: var(--accent-soft); }
.quick-resource-actions { display: flex; justify-content: end; gap: 5px; }
</style>
