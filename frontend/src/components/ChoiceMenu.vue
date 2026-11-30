<script setup lang="ts" generic="T extends string">
import { onBeforeUnmount, ref } from 'vue'
import { Check, ChevronDown } from 'lucide-vue-next'
import { menuIndex, menuPlacement } from './choiceMenu'

const value = defineModel<T>({ required: true })
const props = defineProps<{ label: string; options: readonly { value: T; label: string }[]; disabled?: boolean }>()
const trigger = ref<HTMLButtonElement>()
const menu = ref<HTMLElement>()
const opened = ref(false)
const active = ref(0)
const placement = ref<Record<string, string>>({})

defineExpose({ focus: () => trigger.value?.focus() })

function focusOption() {
  menu.value?.querySelector<HTMLElement>(`[data-choice="${active.value}"]`)?.focus()
}

function position() {
  if (!trigger.value) return
  const position = menuPlacement(trigger.value.getBoundingClientRect(), window.innerWidth, window.innerHeight)
  placement.value = { left: position.left + 'px', width: position.width + 'px',
    top: position.up ? 'auto' : position.top + 'px',
    bottom: position.up ? position.bottom + 'px' : 'auto',
    maxHeight: position.maxHeight + 'px', transformOrigin: position.up ? 'bottom right' : 'top right' }
}

function open(last = false) {
  if (!props.options.length || props.disabled || !menu.value) return
  const selected = props.options.findIndex((option) => option.value === value.value)
  active.value = selected >= 0 ? selected : last ? props.options.length - 1 : 0
  position()
  menu.value.showPopover()
  opened.value = true
  focusOption()
  window.addEventListener('resize', position)
}

function close(restore = false) {
  if (menu.value?.matches(':popover-open')) menu.value.hidePopover()
  opened.value = false
  window.removeEventListener('resize', position)
  if (restore) trigger.value?.focus()
}

function sync(event: ToggleEvent) {
  if (event.newState === 'closed') close()
}

function move(key: string) {
  active.value = menuIndex(active.value, props.options.length, key)
  focusOption()
}

function escape(event: KeyboardEvent) {
  if (!opened.value) return
  event.preventDefault()
  event.stopPropagation()
  close(true)
}

function leave(event: FocusEvent) {
  const next = event.relatedTarget
  if (next instanceof Node && !menu.value?.contains(next) && next !== trigger.value) close()
}
onBeforeUnmount(() => window.removeEventListener('resize', position))
</script>

<template>
  <div class="los-choice" @keydown.esc="escape" @focusout="leave">
    <button ref="trigger" type="button" class="wb-button los-choice-trigger" :aria-label="label"
      aria-haspopup="listbox" :aria-expanded="opened" :disabled="disabled || !options.length"
      @click="opened ? close() : open()" @keydown.down.prevent="open()" @keydown.up.prevent="open(true)">
      <span class="truncate">{{ options.find((item) => item.value === value)?.label ?? label }}</span>
      <ChevronDown class="size-3 shrink-0" aria-hidden="true" />
    </button>
    <div ref="menu" popover="auto" role="listbox" :aria-label="label" class="los-choice-menu" :style="placement"
      @toggle="sync" @keydown.down.prevent="move('ArrowDown')" @keydown.up.prevent="move('ArrowUp')"
      @keydown.home.prevent="move('Home')" @keydown.end.prevent="move('End')">
      <button v-for="(item, index) in options" :key="item.value" type="button" role="option"
        :aria-selected="item.value === value" :data-choice="index" :tabindex="active === index ? 0 : -1"
        class="wb-row w-full" @focus="active = index" @click="value = item.value; close(true)">
        <span class="truncate">{{ item.label }}</span>
        <Check v-if="item.value === value" class="ml-auto size-3.5 shrink-0" aria-hidden="true" />
      </button>
    </div>
  </div>
</template>
