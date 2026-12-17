<script setup lang="ts">
import { onBeforeUnmount, ref, useId } from 'vue'
import { menuPlacement } from './choiceMenu'

const props = defineProps<{ label: string; width: number; role: 'dialog' | 'listbox'; disabled?: boolean; triggerClass?: string; maxHeight?: number }>()
const emit = defineEmits<{ opened: [] }>()
const id = useId()
const trigger = ref<HTMLButtonElement>()
const panel = ref<HTMLElement>()
const opened = ref(false)

function position() {
  if (!trigger.value || !panel.value) return
  const rect = trigger.value.getBoundingClientRect()
  const viewport = window.visualViewport
  const x = viewport?.offsetLeft ?? 0
  const y = viewport?.offsetTop ?? 0
  const height = viewport?.height ?? window.innerHeight
  const top = Math.max(0, Math.min(rect.top - y, height))
  const bottom = Math.max(top, Math.min(rect.bottom - y, height))
  const placement = menuPlacement(
    { left: rect.left - x, right: rect.right - x, top, bottom, width: rect.width },
    viewport?.width ?? window.innerWidth,
    height,
    { minWidth: props.width, preferredHeight: 240, maxHeight: props.maxHeight ?? 340 },
  )
  Object.assign(panel.value.style, {
    left: placement.left + x + 'px',
    width: placement.width + 'px',
    top: placement.up ? 'auto' : placement.top + y + 'px',
    bottom: placement.up ? window.innerHeight - (y + top) + 4 + 'px' : 'auto',
    maxHeight: placement.maxHeight + 'px',
  })
}

function trackPosition(add: boolean) {
  const method = add ? 'addEventListener' : 'removeEventListener'
  window[method]('resize', position)
  window[method]('scroll', position, true)
  window.visualViewport?.[method]('resize', position)
  window.visualViewport?.[method]('scroll', position)
}

function sync(event: ToggleEvent) {
  opened.value = event.newState === 'open'
  trackPosition(opened.value)
}

function open() {
  if (opened.value || !panel.value || props.disabled) return
  trigger.value?.scrollIntoView?.({ block: 'nearest', inline: 'nearest' })
  position()
  panel.value.showPopover()
  emit('opened')
}

function close(restoreFocus = false) {
  if (!opened.value) return
  panel.value?.hidePopover()
  if (restoreFocus) trigger.value?.focus()
}

function escape(event: KeyboardEvent) {
  if (event.isComposing || !opened.value) return
  event.preventDefault()
  event.stopPropagation()
  close(true)
}

defineExpose({ open, close })
onBeforeUnmount(() => trackPosition(false))
</script>

<template>
  <button ref="trigger" type="button" :class="triggerClass" :aria-label="label" :aria-expanded="opened"
    :aria-haspopup="role" :aria-controls="id" :popovertarget="id" :disabled="disabled"
    @click.prevent="opened ? close(true) : open()">
    <slot name="trigger">{{ label }}</slot>
  </button>
  <div :id="id" ref="panel" popover="auto" class="los-anchored-popover"
    :role="role === 'dialog' ? role : undefined" :aria-label="role === 'dialog' ? label : undefined"
    @beforetoggle="sync" @keydown.esc="escape">
    <slot :close="close" />
  </div>
</template>

<style scoped>
.los-anchored-popover {
  position: fixed;
  inset: auto;
  margin: 0;
  padding: 5px;
  overflow: auto;
  overscroll-behavior: contain;
  color: var(--text-primary);
  background: var(--bg-surface-elevated);
  border: 1px solid var(--border-strong);
  border-radius: 12px;
  box-shadow: inset 0 1px 0 var(--rim-light), 0 16px 40px var(--shadow-elevated);
}
</style>
