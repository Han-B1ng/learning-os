<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId, watch } from 'vue'
import { X } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    open: boolean
    busy?: boolean
    title: string
    subtitle?: string
    size?: 'sm' | 'md' | 'lg'
  }>(),
  {
    size: 'md',
  },
)

const emit = defineEmits<{
  (e: 'close'): void
}>()

const dialogRef = ref<HTMLDialogElement | null>(null)
const titleId = useId()
let pressedOutside = false

function isOutsideDialog(event: PointerEvent, dialog: HTMLDialogElement): boolean {
  const rect = dialog.getBoundingClientRect()
  return (
    event.clientX < rect.left ||
    event.clientX > rect.right ||
    event.clientY < rect.top ||
    event.clientY > rect.bottom
  )
}

function handlePointerDown(event: PointerEvent) {
  const dialog = dialogRef.value
  if (!dialog) return
  pressedOutside = isOutsideDialog(event, dialog)
}

function handlePointerUp(event: PointerEvent) {
  const dialog = dialogRef.value
  if (!dialog) return
  if (!props.busy && pressedOutside && isOutsideDialog(event, dialog)) {
    dialog.close()
  }
  pressedOutside = false
}

function handleNativeClose() {
  if (dialogRef.value) {
    dialogRef.value.returnValue = ''
  }
  if (props.open) {
    emit('close')
  }
}

watch(
  () => props.open,
  (isOpen) => {
    const dialog = dialogRef.value
    if (!dialog) return
    if (isOpen && !dialog.open) {
      dialog.showModal()
    } else if (!isOpen && dialog.open) {
      dialog.close()
    }
  },
)

onMounted(() => {
  const dialog = dialogRef.value
  if (props.open && dialog && !dialog.open) {
    dialog.showModal()
  }
})

onBeforeUnmount(() => {
  if (dialogRef.value?.open) {
    dialogRef.value.close()
  }
})
</script>

<template>
  <Teleport to="body">
    <dialog
      ref="dialogRef"
      class="app-modal"
      :class="`app-modal--${size}`"
      :closedby="busy ? 'none' : 'closerequest'"
      @cancel="busy && $event.preventDefault()"
      :aria-labelledby="titleId"
      @close="handleNativeClose"
      @pointerdown="handlePointerDown"
      @pointerup="handlePointerUp"
    >
      <div class="flex shrink-0 items-start justify-between gap-3 border-b border-[var(--border-subtle)] px-4 py-3">
        <div class="min-w-0">
          <h1 :id="titleId" class="text-sm font-semibold text-[var(--text-primary)]">
            {{ title }}
          </h1>
          <p v-if="subtitle" class="mt-0.5 text-xs text-[var(--text-muted)]">
            {{ subtitle }}
          </p>
        </div>
        <button
          type="button"
          class="flex h-7 w-7 shrink-0 items-center justify-center rounded-md text-[var(--text-muted)] hover:bg-[var(--bg-surface-hover)] hover:text-[var(--text-primary)]"
          aria-label="关闭弹窗"
          :disabled="busy"
          @click="dialogRef?.close()"
        >
          <X class="h-4 w-4" />
        </button>
      </div>

      <div class="min-h-0 flex-1 overflow-y-auto p-4">
        <slot />
      </div>
    </dialog>
  </Teleport>
</template>
