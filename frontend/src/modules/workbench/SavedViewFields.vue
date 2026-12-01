<script setup lang="ts">
import { computed, useId } from 'vue'
import type { WorkflowStatusResponse } from '@/api/types'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import IconColorPicker from '@/components/IconColorPicker.vue'
import { PRIORITY_META, PRIORITY_ORDER, type TaskDisplayMode, type TaskFilterState, type TaskGroupBy } from '@/modules/tasks/taskGrouping'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'

const props = defineProps<{ statuses: WorkflowStatusResponse[]; nodes: FlatTreeOption[] }>()
const nameId = useId()
const name = defineModel<string>('name', { required: true })
const icon = defineModel<string | null>('icon', { required: true })
const filters = defineModel<TaskFilterState>('filters', { required: true })
const groupBy = defineModel<TaskGroupBy>('groupBy', { required: true })
const mode = defineModel<TaskDisplayMode>('mode', { required: true })
const nodeId = computed({
  get: () => filters.value.nodeId ?? '',
  set: (id: string) => { filters.value.nodeId = id || undefined },
})
const nodeOptions = computed(() => [
  { value: '', label: '全部知识板块' },
  ...props.nodes.map((node) => ({ value: node.id, label: node.pathLabel })),
  ...(nodeId.value && !props.nodes.some((node) => node.id === nodeId.value)
    ? [{ value: nodeId.value, label: '板块不可用' }] : []),
])
</script>

<template>
  <div class="los-view-fields">
    <div class="los-field">
      <label :for="nameId">名称与图标</label>
      <div class="flex items-center gap-2">
        <IconColorPicker v-model="icon" />
        <input :id="nameId" v-model="name" class="wb-field min-w-0 flex-1" required maxlength="120" placeholder="例如：本周高优未阻塞" />
      </div>
    </div>
    <fieldset>
      <legend>筛选条件</legend>
      <div class="los-view-options">
        <ChoiceMenu v-model="nodeId" label="所属知识板块" :options="nodeOptions" />
        <ChoiceMenu v-model="filters.statusId" label="按状态筛选"
          :options="[{ value: '', label: '全部状态' }, ...statuses.map(st => ({ value: st.id, label: st.name }))]" />
        <ChoiceMenu v-model="filters.priority" label="按优先级筛选"
          :options="[{ value: '', label: '全部优先级' }, ...PRIORITY_ORDER.map(value => ({ value, label: PRIORITY_META[value].label }))]" />
        <ChoiceMenu v-model="filters.dueFilter" label="截止时间范围"
          :options="[{ value: 'all', label: '全部截止时间' }, { value: 'overdue', label: '已逾期' }, { value: 'today', label: '今天到期' },
            { value: 'week', label: '未来 7 天' }, { value: 'none', label: '无截止日' }, { value: 'range', label: '自定义日期范围' }]" />
      </div>
      <div v-if="filters.dueFilter === 'range'" class="los-view-options mt-2">
        <label class="los-field">截止日期从<input v-model="filters.dueFrom" type="date" class="wb-field" :max="filters.dueTo || undefined" /></label>
        <label class="los-field">截止日期至<input v-model="filters.dueTo" type="date" class="wb-field" :min="filters.dueFrom || undefined" /></label>
      </div>
      <div class="los-view-options mt-2">
        <label class="filter-check"><input v-model="filters.includeSubtree" type="checkbox" :disabled="!nodeId" /> 包含子板块</label>
        <label class="filter-check"><input v-model="filters.onlyUnblocked" type="checkbox" /> 仅未阻塞</label>
        <label class="filter-check"><input v-model="filters.showArchived" type="checkbox" /> 含已归档</label>
      </div>
    </fieldset>
    <fieldset>
      <legend>显示配置</legend>
      <div class="los-view-options">
        <ChoiceMenu v-model="groupBy" label="任务分组"
          :options="[{ value: 'status', label: '按状态分组' }, { value: 'node', label: '按板块分组' }, { value: 'priority', label: '按优先级分组' }]" />
        <ChoiceMenu v-model="mode" label="展示形态" :options="[{ value: 'list', label: '列表' }, { value: 'board', label: '看板' }]" />
      </div>
    </fieldset>
  </div>
</template>
