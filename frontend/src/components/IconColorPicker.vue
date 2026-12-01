<script setup lang="ts">
import { computed, useId } from 'vue'
import { Check, ChevronDown } from 'lucide-vue-next'
import {
  encodeIcon, iconCatalog, iconColorKeys, iconColorValue, iconColors, iconKeys, iconLabels, parseIcon,
  type IconKey,
} from '@/modules/workbench/iconCatalog'

const props = withDefaults(defineProps<{ fallback?: IconKey; label?: string }>(), { fallback: 'layers', label: '图标与颜色' })
const model = defineModel<string | null>({ required: true })
const selection = computed(() => parseIcon(model.value, props.fallback))
const id = useId()
</script>

<template>
  <div class="los-icon-control">
    <button type="button" class="wb-button wb-outlined" :aria-label="label" :popovertarget="id">
      <component :is="iconCatalog[selection.iconKey]" class="size-4" :style="{ color: iconColorValue(selection.colorKey) }" />
      <ChevronDown class="size-3" />
    </button>
    <div :id="id" popover class="wb-popover los-icon-picker">
      <fieldset>
        <legend>颜色</legend>
        <div class="los-swatch-row">
          <button v-for="color in iconColorKeys" :key="color" type="button" class="los-swatch"
            :aria-label="iconColors[color].label" :aria-pressed="selection.colorKey === color"
            :style="{ '--swatch': iconColorValue(color) }" @click="model = encodeIcon(color, selection.iconKey)">
            <Check v-if="selection.colorKey === color" class="size-3" />
          </button>
        </div>
      </fieldset>
      <fieldset>
        <legend>图标</legend>
        <div class="los-icon-grid">
          <button v-for="icon in iconKeys" :key="icon" type="button" class="wb-icon"
            :aria-label="iconLabels[icon]" :aria-pressed="selection.iconKey === icon"
            @click="model = encodeIcon(selection.colorKey ?? 'indigo', icon)">
            <component :is="iconCatalog[icon]" class="size-4" />
          </button>
        </div>
      </fieldset>
      <button type="button" class="wb-button" @click="model = null">恢复默认图标</button>
    </div>
  </div>
</template>
