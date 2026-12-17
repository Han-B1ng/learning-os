<script lang="ts">
import type { GraphForces } from './forceLayout'
import type { TrackpadSwipeMode } from './wheelGesture'

export interface GraphPreferences extends GraphForces {
  layout: 'force' | 'radial'
  trackpadMode: TrackpadSwipeMode
  showLinks: boolean
  showRoot: boolean
  showLabels: boolean
  showLegend: boolean
  islands: boolean
  bottlenecks: boolean
  pinOnDrag: boolean
  nodeScale: number
  edgeWidth: number
}
</script>

<script setup lang="ts">
import { ref } from 'vue'
import { ChevronDown, RotateCcw, Search, SlidersHorizontal } from 'lucide-vue-next'

defineProps<{
  matches: { id: string; label: string }[]
  matchCount: number
  enablePin: boolean
  islandCount: number
  bottleneckCount: number
  showArchivedToggle?: boolean
}>()
const settings = defineModel<GraphPreferences>({ required: true })
const search = defineModel<string>('search', { required: true })
const includeArchived = defineModel<boolean>('includeArchived', { default: false })
const emit = defineEmits<{ locate: [id: string]; select: [id: string]; evolve: [] }>()

const expanded = ref(false)
const displaySliders = [
  { key: 'nodeScale', label: '节点大小', min: 0.5, max: 1.6, step: 0.05 },
  { key: 'edgeWidth', label: '连线粗细', min: 0.4, max: 2.5, step: 0.1 },
] as const
const forceSliders = [
  { key: 'repulsion', label: '节点斥力', min: 0.15, max: 3, step: 0.05 },
  { key: 'linkDistance', label: '连线间距', min: 45, max: 240, step: 5 },
  { key: 'gravity', label: '中心引力', min: 0, max: 3, step: 0.05 },
] as const

function change<K extends keyof GraphPreferences>(key: K, value: GraphPreferences[K]) {
  settings.value = { ...settings.value, [key]: value }
}

function toggle(key: 'showLinks' | 'showRoot' | 'islands' | 'bottlenecks' | 'showLabels' | 'showLegend' | 'pinOnDrag') {
  change(key, !settings.value[key])
}
</script>

<template>
  <div class="control" @keydown.esc.stop="expanded = false">
    <button
      class="control-toggle" type="button" aria-label="图谱设置"
      :aria-expanded="expanded" title="图谱设置" @click="expanded = !expanded"
    >
      <SlidersHorizontal :size="16" />
    </button>

    <div v-if="expanded" class="control-panel" role="region" aria-label="图谱设置">
      <details open>
        <summary>筛选 <ChevronDown :size="13" /></summary>
        <label class="search">
          <Search :size="14" />
          <input v-model="search" type="search" maxlength="100" placeholder="搜索节点…" aria-label="搜索图谱节点"
            @keydown.enter.prevent="matches[0] && emit('select', matches[0].id)" />
        </label>
        <div v-if="search.trim()" class="results">
          <p role="status">{{ matchCount ? `${matchCount} 个匹配节点` : '没有匹配节点' }}</p>
          <button v-for="match in matches" :key="match.id" class="result" type="button"
            @focus="emit('locate', match.id)" @click="emit('select', match.id)">
            {{ match.label }}
          </button>
        </div>
        <label class="setting">跨板块关联 <input type="checkbox" :checked="settings.showLinks" @change="toggle('showLinks')" /></label>
        <label class="setting">孤岛节点 <small>{{ islandCount }}</small><input type="checkbox" :checked="settings.islands" @change="toggle('islands')" /></label>
        <label class="setting">阻塞瓶颈 <small>{{ bottleneckCount }}</small><input type="checkbox" :checked="settings.bottlenecks" @change="toggle('bottlenecks')" /></label>
        <label class="setting">空间虚拟根 <input type="checkbox" :checked="settings.showRoot" @change="toggle('showRoot')" /></label>
        <label v-if="showArchivedToggle" class="setting">包含已归档板块 <input type="checkbox" :checked="includeArchived" @change="includeArchived = !includeArchived" /></label>
      </details>

      <details>
        <summary>显示 <ChevronDown :size="13" /></summary>
        <label class="setting">布局
          <select :value="settings.layout" @change="change('layout', ($event.target as HTMLSelectElement).value === 'radial' ? 'radial' : 'force')">
            <option value="force">力导向星云</option>
            <option value="radial">层级径向</option>
          </select>
        </label>
        <label class="setting">触控板双指
          <select :value="settings.trackpadMode" @change="change('trackpadMode', ($event.target as HTMLSelectElement).value === 'zoom' ? 'zoom' : 'pan')">
            <option value="pan">平移（捏合缩放）</option>
            <option value="zoom">柔和缩放</option>
          </select>
        </label>
        <label class="setting">节点标签 <input type="checkbox" :checked="settings.showLabels" @change="toggle('showLabels')" /></label>
        <label class="setting">图例 <input type="checkbox" :checked="settings.showLegend" @change="toggle('showLegend')" /></label>
        <label v-if="enablePin" class="setting">拖拽后固定 <input type="checkbox" :checked="settings.pinOnDrag" @change="toggle('pinOnDrag')" /></label>
        <label v-for="slider in displaySliders" :key="slider.key" class="slider">
          <span>{{ slider.label }} <output>{{ Number(settings[slider.key].toFixed(2)) }}×</output></span>
          <input type="range" :min="slider.min" :max="slider.max" :step="slider.step" :value="settings[slider.key]"
            @input="change(slider.key, ($event.target as HTMLInputElement).valueAsNumber)" />
        </label>
      </details>

      <details>
        <summary>物理参数 <ChevronDown :size="13" /></summary>
        <fieldset :disabled="settings.layout !== 'force'" aria-label="力导向参数">
          <label v-for="slider in forceSliders" :key="slider.key" class="slider">
            <span>{{ slider.label }} <output>{{ Number(settings[slider.key].toFixed(2)) }}</output></span>
            <input type="range" :min="slider.min" :max="slider.max" :step="slider.step" :value="settings[slider.key]"
              @input="change(slider.key, ($event.target as HTMLInputElement).valueAsNumber)" />
          </label>
          <button type="button" class="evolve" @click="emit('evolve')"><RotateCcw :size="13" /> 重新排布演化</button>
        </fieldset>
      </details>
    </div>
  </div>
</template>

<style scoped>
.control { position: relative; font-size: 12px; }
.control-toggle, .control-panel {
  border: 1px solid var(--border-strong);
  background: color-mix(in srgb, var(--bg-surface-elevated) 90%, transparent);
  backdrop-filter: blur(16px);
  color: var(--text-primary);
  box-shadow: inset 0 1px 0 var(--rim-light), 0 12px 32px var(--shadow-elevated);
}
.control-toggle { display: grid; place-items: center; width: 38px; height: 34px; margin-left: auto; border-radius: 12px; cursor: pointer; }
.control-toggle:hover, .control-toggle[aria-expanded="true"] { background: var(--bg-surface-hover); }
.control-panel { position: absolute; top: 42px; right: 0; width: min(246px, calc(100cqw - 24px)); max-height: min(590px, calc(100cqh - 76px)); overflow: auto; overscroll-behavior: contain; border-radius: 13px; }
details + details { border-top: 1px solid var(--border-subtle); }
details { padding: 8px 12px; }
summary { display: flex; align-items: center; justify-content: space-between; cursor: pointer; font-weight: 600; padding: 4px 0; list-style: none; }
summary::-webkit-details-marker { display: none; }
details[open] summary svg { transform: rotate(180deg); }
.search { display: flex; align-items: center; gap: 7px; margin: 6px 0; padding: 5px 8px; border-radius: 7px; border: 1px solid var(--border-subtle); color: var(--text-muted); }
.search input { width: 100%; min-width: 0; color: var(--text-primary); }
.results { max-height: 144px; overflow: auto; margin-bottom: 6px; }
.results p { padding: 2px 6px; color: var(--text-muted); }
.result { display: block; width: 100%; padding: 4px 6px; border-radius: 5px; text-align: left; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; cursor: pointer; }
.result:hover, .result:focus-visible { background: var(--bg-surface-hover); }
.setting, .slider span { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.setting { min-height: 28px; }
.setting small { margin-left: auto; color: var(--text-muted); font-variant-numeric: tabular-nums; }
.setting select { max-width: 70%; padding: 3px; border-radius: 5px; background: var(--bg-app); }
input[type="range"], input[type="checkbox"] { accent-color: var(--accent); }
.slider { display: block; margin: 7px 0 3px; }
.slider input { width: 100%; }
.slider output { color: var(--text-muted); font-variant-numeric: tabular-nums; }
fieldset:disabled { opacity: .48; }
.evolve { display: flex; align-items: center; gap: 6px; padding: 5px 8px; border-radius: 6px; border: 1px solid var(--border-subtle); margin: 6px 0 2px; cursor: pointer; }
button:focus-visible, input:focus-visible, summary:focus-visible, select:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
</style>
