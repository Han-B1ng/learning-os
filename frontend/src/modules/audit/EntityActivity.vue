<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ArrowUp, Circle, MessageSquare } from 'lucide-vue-next'
import type { ActivityEntity } from '@/api/activities'
import type { WorkflowStatusResponse } from '@/api/types'
import { useEntityActivitiesQuery, useEntityCommentMutation } from '@/api/queries'
import MarkdownContent from '@/modules/tasks/MarkdownContent.vue'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { formatActivityAction } from './auditUtils'

const props = defineProps<{
  workspaceId: string; entityId: string; entityType: ActivityEntity; nodes: FlatTreeOption[]
  mode: 'stream' | 'preview' | 'summary'
  statuses?: WorkflowStatusResponse[]
}>()
const emit = defineEmits<{ openTask: [id: string]; viewAll: [] }>()
const query = useEntityActivitiesQuery(() => props.workspaceId, props.entityType, () => props.entityId)
const mutation = useEntityCommentMutation()
const draft = ref('')
const error = ref(false)
const composing = ref(false)
const input = ref<HTMLTextAreaElement>()
const events = computed(() => {
  const items = new Map(query.data.value?.pages.flatMap((page) => page.items).map((item) => [item.id, item]))
  return [...items.values()].sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt))
})
const bodyOf = (item: (typeof events.value)[number]) =>
  item.action === props.entityType + '.commented' && typeof item.summary?.body === 'string' ? item.summary.body : null
const displayed = computed(() => props.mode === 'summary'
  ? events.value.filter((event) => bodyOf(event) !== null).slice(0, 1)
  : props.mode === 'preview' ? events.value.slice(0, 5) : [...events.value].reverse())

function actionLabel(entry: (typeof events.value)[number]) {
  const { verb } = formatActivityAction(entry)
  const statusId = entry.summary?.statusId
  if (entry.action !== 'task.updated' || typeof statusId !== 'string') return verb
  const status = props.statuses?.find((item) => item.id === statusId)
  return status ? `${verb} · ${status.name}` : verb
}

const relative = new Intl.RelativeTimeFormat('zh-CN', { numeric: 'auto' })
function time(iso: string) {
  const minutes = Math.round((Date.parse(iso) - Date.now()) / 60_000)
  if (!Number.isFinite(minutes)) return ''
  if (Math.abs(minutes) < 1) return '刚刚'
  if (Math.abs(minutes) < 60) return relative.format(minutes, 'minute')
  if (Math.abs(minutes) < 1440) return relative.format(Math.round(minutes / 60), 'hour')
  return relative.format(Math.round(minutes / 1440), 'day')
}
async function submit() {
  const body = draft.value.trim()
  if (!body || mutation.isPending.value) return
  const id = props.entityId
  const workspace = props.workspaceId
  error.value = false
  try {
    await mutation.mutateAsync({ workspaceId: workspace, kind: props.entityType, id, body })
    if (id === props.entityId && workspace === props.workspaceId) {
      if (draft.value.trim() === body) draft.value = ''
      if (props.mode === 'summary') composing.value = false
    }
  } catch {
    if (id === props.entityId && workspace === props.workspaceId) error.value = true
  }
}
watch(() => [props.workspaceId, props.entityId], () => {
  draft.value = ''; composing.value = false; error.value = false
})
function start() {
  composing.value = true
  void nextTick(() => input.value?.focus())
}
</script>

<template>
  <div class="los-activity" :class="'is-' + mode">
    <div v-if="mode === 'stream'" class="los-section-title">
      <h2>学习动态</h2>
      <button v-if="query.hasNextPage.value" type="button" class="wb-button"
        :disabled="query.isFetchingNextPage.value" @click="query.fetchNextPage()">加载更早动态</button>
    </div>
    <p v-if="query.isError.value" class="los-muted">暂时无法加载动态。
      <button type="button" class="wb-button" @click="query.refetch()">重试</button>
    </p>
    <p v-else-if="query.isLoading.value" role="status" class="los-muted">正在加载动态…</p>
    <p v-else-if="!displayed.length && mode !== 'summary'" class="los-muted">暂无动态</p>
    <ol v-if="displayed.length" class="los-activity-list">
      <li v-for="entry in displayed" :key="entry.id" :class="{ 'is-comment': bodyOf(entry) !== null && mode !== 'preview' }">
        <Circle v-if="bodyOf(entry) === null && mode === 'stream'" class="los-event-marker" aria-hidden="true" />
        <div class="los-event-meta">
          <strong>{{ formatActivityAction(entry).actorLabel }}</strong>
          <span v-if="entry.actorType === 'ai' || entry.source === 'mcp'" class="wb-badge">via MCP</span>
          <span v-if="bodyOf(entry) === null">{{ actionLabel(entry) }}</span>
          <span v-else-if="mode === 'preview'">记录了学习进展</span>
          <time :datetime="entry.createdAt">{{ time(entry.createdAt) }}</time>
        </div>
        <MarkdownContent v-if="mode !== 'preview' && bodyOf(entry) !== null" :text="bodyOf(entry)"
          :nodes="nodes" @open-task="emit('openTask', $event)" />
      </li>
    </ol>
    <button v-if="mode === 'preview'" type="button" class="wb-button" @click="emit('viewAll')">查看全部</button>
    <button v-if="mode === 'summary' && !composing" type="button" class="los-summary-trigger" @click="start">
      <MessageSquare class="size-4" /> 撰写阶段学习小结…
    </button>
    <form v-if="mode === 'stream' || (mode === 'summary' && composing)" class="los-comment" @submit.prevent="submit">
      <textarea ref="input" v-model="draft" rows="2" maxlength="10000" aria-label="学习进展"
        :placeholder="entityType === 'task' ? '记录学习进展、实验结论或复盘笔记…' : '记录阶段小结…'"
        @keydown.meta.enter.prevent="submit" @keydown.ctrl.enter.prevent="submit" />
      <div class="los-comment-actions">
        <span v-if="error" role="alert" class="wb-error">评论暂时无法提交，草稿已保留。</span>
        <button v-if="mode === 'summary'" type="button" class="wb-button" @click="composing = false">取消</button>
        <button type="submit" class="wb-button wb-outlined" :disabled="!draft.trim() || mutation.isPending.value">
          <ArrowUp class="size-3.5" /> 发送
        </button>
      </div>
    </form>
  </div>
</template>
