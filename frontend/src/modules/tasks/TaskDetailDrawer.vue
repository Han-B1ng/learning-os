<script setup lang="ts">
import { useWorkspaceRole } from '@/composables/useWorkspaceRole'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  ArrowDown,
  ArrowLeft,
  CheckCircle2,
  Circle,
  CircleDashed,
  CircleDot,
  Clock,
  XCircle,
  ArrowUp,
  Box,
  CalendarDays,
  Copy,
  Archive,
  ArchiveRestore,
  ArrowUpRight,
  Check,
  FileText,
  Globe,
  Link2,
  Pencil,
  Plus,
  Trash2,
  X,
} from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { normalizeApiError } from '@/api/client'
import {
  useAddTaskDependencyMutation,
  useAddTaskLinkedNodeMutation,
  useArchiveTaskMutation,
  useCreateResourceMutation,
  useCreateTaskMutation,
  useDeleteResourceMutation,
  useOrganizeTaskMutation,
  useRemoveTaskDependencyMutation,
  useRemoveTaskLinkedNodeMutation,
  useResourcesQuery,
  useTaskDetailQuery,
  useWorkspaceMembersQuery,
  useTasksQuery,
  useTrashTaskMutation,
  useUnarchiveTaskMutation,
  useUpdateTaskMutation,
} from '@/api/queries'
import type { TaskPriority, TaskResponse, UUID, WorkflowStatusResponse } from '@/api/types'
import type { FlatTreeOption } from '@/modules/tree/treeUtils'
import { useWorkbenchStore } from '@/stores/workbench'
import { PRIORITY_META, PRIORITY_ORDER, statusCategoryColorVar } from './taskGrouping'
import MarkdownContent from './MarkdownContent.vue'
import { safeHttpUrl } from './markdown'
import { menuPlacement } from '@/components/choiceMenu'
import { formatDueDate } from './taskGrouping'
import AnchoredPopover from '@/components/AnchoredPopover.vue'
import ChoiceMenu from '@/components/ChoiceMenu.vue'
import NodePickerPopover from '@/components/NodePickerPopover.vue'
import QuickResourcePopover from '@/components/QuickResourcePopover.vue'
import type { ResourceDraft } from '@/components/resourceUrl'
import EntityActivity from '@/modules/audit/EntityActivity.vue'
import NotionArchiveModal from '@/modules/integration/NotionArchiveModal.vue'
import NotionPreviewModal from '@/modules/integration/NotionPreviewModal.vue'
import NotionSearchModal from '@/modules/integration/NotionSearchModal.vue'
import { isNotionResourceUrl } from '@/modules/integration/notionUtils'
import ReviewSection from '@/modules/planning/ReviewSection.vue'
import WikilinkTextarea from './WikilinkTextarea.vue'

const props = defineProps<{
  workspaceId: UUID
  taskId: UUID | null
  statuses: WorkflowStatusResponse[]
  taskOrder?: UUID[]
  nodes: FlatTreeOption[]
}>()

const emit = defineEmits<{
  close: []
  selectTask: [taskId: UUID]
}>()

const router = useRouter()
const store = useWorkbenchStore()
const { readonly: readOnly } = useWorkspaceRole(() => props.workspaceId)

const trashing = ref(false)

const detailQuery = useTaskDetailQuery(
  () => props.workspaceId,
  () => (trashing.value ? null : props.taskId),
)
const resourcesQuery = useResourcesQuery(
  () => (props.taskId ? props.workspaceId : null),
  () => (props.taskId ? { taskId: props.taskId } : {}),
)
const allTasksQuery = useTasksQuery(
  () => (props.taskId ? props.workspaceId : null),
  () => ({ includeInbox: false }),
)

const organizeTask = useOrganizeTaskMutation()
const updateTask = useUpdateTaskMutation()
const createTask = useCreateTaskMutation()
const addDep = useAddTaskDependencyMutation()
const removeDep = useRemoveTaskDependencyMutation()
const addLinkedNode = useAddTaskLinkedNodeMutation()
const removeLinkedNode = useRemoveTaskLinkedNodeMutation()
const createResource = useCreateResourceMutation()
const deleteResource = useDeleteResourceMutation()
const archiveTask = useArchiveTaskMutation()
const unarchiveTask = useUnarchiveTaskMutation()
const trashTask = useTrashTaskMutation()
const notionArchiveOpen = ref(false)
const notionSearchOpen = ref(false)
const previewResourceId = ref<UUID | null>(null)

const assigneePopover = ref<InstanceType<typeof AnchoredPopover>>()
const memberSearch = ref('')
const assigneeError = ref('')
const members = useWorkspaceMembersQuery(() => props.taskId ? props.workspaceId : null)
const matchingMembers = computed(() => {
  const search = memberSearch.value.trim().toLowerCase()
  return (members.data.value ?? []).filter(member =>
    [member.displayName, member.email].some(text => text.toLowerCase().includes(search)),
  )
})

async function setAssignee(userId?: UUID) {
  const task = detail.value
  if (!task || readOnly.value) return
  assigneeError.value = ''
  try {
    await updateTask.mutateAsync({
      workspaceId: task.workspaceId,
      taskId: task.id,
      payload: { version: task.version, assigneeUserId: userId, clearAssignee: !userId },
    })
    assigneePopover.value?.close(true)
  } catch (error) {
    assigneeError.value = normalizeApiError(error).message
  }
}

const detail = computed(() => detailQuery.data.value ?? null)
const resources = computed(() => resourcesQuery.data.value ?? [])
const currentStatus = computed(() => props.statuses.find((s) => s.id === detail.value?.statusId))
const statusGlyph = computed(() => ({
  backlog: CircleDashed, todo: Circle, in_progress: CircleDot, review: Clock, done: CheckCircle2, canceled: XCircle,
})[currentStatus.value?.category ?? 'backlog'])
const priorityBars = computed(() => ({ none: 0, low: 1, medium: 2, high: 3, urgent: 3 })[detail.value?.priority ?? 'none'])
const doneStatus = computed(() => props.statuses.find((s) => s.category === 'done'))
const todoStatus = computed(
  () => props.statuses.find((s) => s.category === 'todo') ?? props.statuses.find((s) => s.category === 'backlog'),
)

const nodePathLabel = computed(() => {
  if (!detail.value?.nodeId) return '收件箱'
  return props.nodes.find((n) => n.id === detail.value?.nodeId)?.name ?? detail.value.nodeName ?? '知识板块'
})

// Title editing
const titleDraft = ref('')
const editingTitle = ref(false)

// Dates
const startDateDraft = ref('')
const dueDateDraft = ref('')
const dateError = ref('')
const dateOpen = ref(false)
const dateTrigger = ref<HTMLButtonElement>()
const datePopover = ref<HTMLFormElement>()
const datePlacement = ref<Record<string, string>>({})
function openDates() {
  if (datePopover.value?.matches(':popover-open')) { closeDates(); return }
  if (!detail.value || !dateTrigger.value || !datePopover.value) return
  startDateDraft.value = detail.value.startDate ?? ''
  dueDateDraft.value = detail.value.dueDate ?? ''
  dateError.value = ''
  const placement = menuPlacement(dateTrigger.value.getBoundingClientRect(), window.innerWidth, window.innerHeight)
  datePlacement.value = { left: placement.left + 'px', width: placement.width + 'px',
    top: placement.up ? 'auto' : placement.top + 'px', bottom: placement.up ? placement.bottom + 'px' : 'auto',
    maxHeight: placement.maxHeight + 'px' }
  datePopover.value.showPopover()
  dateOpen.value = true
}
function closeDates() {
  if (datePopover.value?.matches(':popover-open')) datePopover.value.hidePopover()
  dateOpen.value = false
}
const formTitle = ref<HTMLInputElement>()
const panel = ref<HTMLElement>()
const closeBtn = ref<HTMLButtonElement>()
const currentIndex = computed(() => props.taskOrder?.indexOf(props.taskId ?? '') ?? -1)
const taskCount = computed(() => props.taskOrder?.length ?? 0)
const primaryNode = computed(() => props.nodes.find((node) => node.id === detail.value?.nodeId))
const parentNode = computed(() => props.nodes.find((node) => node.id === primaryNode.value?.node.parentId))
const statusValue = computed({ get: () => detail.value?.statusId ?? '', set: (status) => void changeStatus(status) })
const priorityValue = computed<TaskPriority>({ get: () => detail.value?.priority ?? 'none', set: (value) => void changePriority(value) })

let previousFocus: HTMLElement | null = null

function onWindowKeydown(event: KeyboardEvent) {
  if (event.key !== 'Escape' || event.defaultPrevented || event.isComposing) return
  try {
    if (document.querySelector('dialog[open], [aria-modal="true"], :popover-open')) return
  } catch {
    if (document.querySelector('dialog[open], [aria-modal="true"]')) return
  }
  if (editingTitle.value || editingDesc.value) return
  if (event.target instanceof Element && event.target.closest('input, textarea, select, [contenteditable]')) return
  event.preventDefault()
  emit('close')
}

onMounted(() => {
  previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
  window.addEventListener('keydown', onWindowKeydown)
  void nextTick(() => {
    ;(closeBtn.value ?? panel.value)?.focus()
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onWindowKeydown)
  if (previousFocus?.isConnected) {
    previousFocus.focus()
  }
  previousFocus = null
})

function step(offset: number) {
  if (currentIndex.value < 0) return
  const next = props.taskOrder?.[currentIndex.value + offset]
  if (next) emit('selectTask', next)
}

function key(event: KeyboardEvent) {
  if (event.defaultPrevented || event.altKey || event.metaKey || event.ctrlKey ||
      (event.target instanceof Element && event.target.closest('input,textarea,[contenteditable], [role="listbox"], .los-choice'))) return
  if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
    event.preventDefault()
    step(event.key === 'ArrowUp' ? -1 : 1)
  }
}

const copyFeedback = ref('')
watch(() => props.taskId, () => { copyFeedback.value = '' })

async function copy(kind: 'id' | 'link') {
  if (!detail.value) return
  try {
    const href = router.resolve({ query: { ...router.currentRoute.value.query, task: detail.value.id } }).href
    await navigator.clipboard.writeText(kind === 'id' ? detail.value.identifier : new URL(href, window.location.href).href)
    copyFeedback.value = kind === 'id' ? '已复制编号' : '已复制链接'
  } catch {
    copyFeedback.value = '无法访问剪贴板'
  }
}

async function changeNode(nodeId: UUID | null) {
  const task = detail.value
  if (!task || !nodeId || nodeId === task.nodeId || organizeTask.isPending.value) return
  try {
    await organizeTask.mutateAsync({ workspaceId: props.workspaceId, taskId: task.id, payload: { nodeId, version: task.version } })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

// Description (Markdown + [[wikilinks]])
const editingDesc = ref(false)
const descDraft = ref('')

// Dependency picker (AnchoredPopover)
const depPopover = ref<InstanceType<typeof AnchoredPopover>>()
const depSearchInput = ref<HTMLInputElement | null>(null)
const depQuery = ref('')
const depError = ref('')

function openDepPicker() {
  depQuery.value = ''
  depError.value = ''
  void nextTick(() => depSearchInput.value?.focus())
}

// Subtask creation
const subtaskOpen = ref(false)
const subtaskDraft = ref('')

watch(
  detail,
  (next) => {
    if (!next) return
    if (!editingTitle.value) titleDraft.value = next.title
    if (!editingDesc.value) descDraft.value = next.description ?? ''
    startDateDraft.value = next.startDate ?? ''
    dueDateDraft.value = next.dueDate ?? ''
    dateError.value = ''
  },
  { immediate: true },
)

watch(
  () => props.taskId,
  () => {
    editingTitle.value = false
    editingDesc.value = false
    depPopover.value?.close()
    depQuery.value = ''
    depError.value = ''
    subtaskOpen.value = false
    subtaskDraft.value = ''
    dateError.value = ''
    closeDates()
    notionArchiveOpen.value = false
  },
)

const subtaskStats = computed(() => {
  const subs = detail.value?.subtasks ?? []
  const doneIds = new Set(props.statuses.filter((s) => s.category === 'done').map((s) => s.id))
  const doneCount = subs.filter((s) => doneIds.has(s.statusId)).length
  return { done: doneCount, total: subs.length }
})

const depCandidates = computed(() => {
  const current = detail.value
  if (!current) return []
  const existing = new Set(current.blockedBy.map((b) => b.id))
  const q = depQuery.value.trim().toLowerCase()
  return (allTasksQuery.data.value ?? [])
    .filter((t) => {
      if (t.id === current.id || t.parentTaskId || t.archivedAt || existing.has(t.id)) return false
      if (!q) return true
      return t.title.toLowerCase().includes(q) || t.identifier.toLowerCase().includes(q)
    })
    .slice(0, 8)
})

const availableLinkNodes = computed(() => {
  const current = detail.value
  if (!current) return []
  const linked = new Set(current.linkedNodes.map((n) => n.nodeId))
  if (current.nodeId) linked.add(current.nodeId)
  return props.nodes.filter((row) => !linked.has(row.id))
})

async function saveTitle() {
  const current = detail.value
  editingTitle.value = false
  if (!current) return
  const trimmed = titleDraft.value.trim()
  if (!trimmed || trimmed === current.title) {
    titleDraft.value = current.title
    return
  }
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { title: trimmed, version: current.version },
    })
  } catch (err) {
    titleDraft.value = current.title
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function changeStatus(statusId: UUID) {
  const current = detail.value
  if (!current || current.statusId === statusId) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { statusId, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function changePriority(priority: TaskPriority) {
  const current = detail.value
  if (!current || current.priority === priority) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { priority, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function saveDates() {
  const current = detail.value
  if (!current) return
  const start = startDateDraft.value || null
  const due = dueDateDraft.value || null
  if (start && due && start > due) {
    dateError.value = '开始日期不能晚于截止日期'
    return
  }
  dateError.value = ''
  if (start === (current.startDate ?? null) && due === (current.dueDate ?? null)) { closeDates(); return }
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { startDate: start, dueDate: due, version: current.version },
    })
    closeDates()
  } catch (err) {
    dateError.value = normalizeApiError(err).message
  }
}

async function saveDescription() {
  const current = detail.value
  if (!current) return
  const nextVal = descDraft.value.trim() || null
  editingDesc.value = false
  if (nextVal === (current.description ?? null)) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: current.id,
      payload: { description: nextVal, version: current.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAddDependency(blockerTaskId: UUID) {
  const current = detail.value
  if (!current || addDep.isPending.value) return
  depError.value = ''
  try {
    await addDep.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { blockerTaskId }],
    })
    depQuery.value = ''
    depPopover.value?.close(true)
    store.pushToast('已添加先修依赖', 'success')
  } catch (err) {
    const normalized = normalizeApiError(err)
    depError.value =
      normalized.status === 409
        ? '无法添加：该依赖会导致自阻塞或形成循环依赖。'
        : normalized.message
  }
}

async function handleRemoveDependency(blockerTaskId: UUID) {
  const current = detail.value
  if (!current) return
  try {
    await removeDep.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, blockerTaskId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

function isSubtaskDone(sub: TaskResponse): boolean {
  return props.statuses.find((s) => s.id === sub.statusId)?.category === 'done'
}

async function toggleSubtask(sub: TaskResponse) {
  const nextStatus = isSubtaskDone(sub) ? todoStatus.value : doneStatus.value
  if (!nextStatus) return
  try {
    await updateTask.mutateAsync({
      workspaceId: props.workspaceId,
      taskId: sub.id,
      payload: { statusId: nextStatus.id, version: sub.version },
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function submitSubtask() {
  const current = detail.value
  const title = subtaskDraft.value.trim()
  if (!current || !title || createTask.isPending.value) return
  try {
    await createTask.mutateAsync({
      workspaceId: props.workspaceId,
      payload: {
        title,
        nodeId: current.nodeId,
        parentTaskId: current.id,
        statusId: todoStatus.value?.id,
      },
    })
    subtaskDraft.value = ''
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleTrashSubtask(sub: TaskResponse) {
  try {
    await trashTask.mutateAsync({
      workspaceId: props.workspaceId,
      args: [sub.id, { version: sub.version }],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleAddLinkedNode(nodeId: UUID | null) {
  const current = detail.value
  if (!current || !nodeId || addLinkedNode.isPending.value) return
  try {
    await addLinkedNode.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { nodeId }],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleRemoveLinkedNode(nodeId: UUID) {
  const current = detail.value
  if (!current) return
  try {
    await removeLinkedNode.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, nodeId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function submitResource(draft: ResourceDraft) {
  const current = detail.value
  if (!current) return
  await createResource.mutateAsync({
    workspaceId: props.workspaceId,
    args: [{ taskId: current.id, ...draft }],
  })
}

async function handleDeleteResource(resourceId: UUID) {
  try {
    await deleteResource.mutateAsync({
      workspaceId: props.workspaceId,
      args: [resourceId],
    })
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleToggleArchive() {
  const current = detail.value
  if (!current) return
  try {
    if (current.archivedAt) {
      await unarchiveTask.mutateAsync({
        workspaceId: props.workspaceId,
        args: [current.id, { version: current.version }],
      })
      store.pushToast('已取消归档', 'success')
    } else {
      await archiveTask.mutateAsync({
        workspaceId: props.workspaceId,
        args: [current.id, { version: current.version }],
      })
      store.pushToast('已归档任务', 'success')
    }
  } catch (err) {
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}

async function handleTrash() {
  const current = detail.value
  if (!current) return
  trashing.value = true
  try {
    await trashTask.mutateAsync({
      workspaceId: props.workspaceId,
      args: [current.id, { version: current.version }],
    })
    store.pushToast('已移入回收站', 'success')
    emit('close')
  } catch (err) {
    trashing.value = false
    store.pushToast(normalizeApiError(err).message, 'error')
  }
}
</script>

<template>
  <section ref="panel" class="los-task-view" role="region" aria-label="任务详情" tabindex="-1" @keydown="key">
    <div class="los-task-shell">
      <header class="los-task-header">
        <div class="los-task-path compact-task-path">
          <button type="button" class="wb-button back-to-list" @click="emit('close')">
            <ArrowLeft class="size-3.5 shrink-0" /> <span>返回列表</span>
          </button>
          <RouterLink v-if="detail" class="wb-button task-crumb" :title="nodePathLabel"
            :to="detail.nodeId ? { name: 'node', params: { nodeId: detail.nodeId } } : { name: 'inbox' }">
            <Box class="size-3.5 shrink-0" /><span class="truncate">{{ nodePathLabel }}</span>
          </RouterLink>
          <button v-if="detail" class="wb-button task-crumb font-mono shrink-0" type="button" aria-label="复制任务编号" @click="copy('id')">
            <Copy class="size-3" /> {{ detail.identifier }}
          </button>
        </div>
        <div class="los-task-controls">
          <span role="status" class="los-copy-feedback">{{ copyFeedback }}</span>
          <span v-if="currentIndex >= 0" class="los-muted font-mono">{{ currentIndex + 1 }} / {{ taskCount }}</span>
          <button type="button" class="wb-icon" aria-label="上一条任务" :disabled="currentIndex < 1" @click="step(-1)"><ArrowUp class="size-4" /></button>
          <button type="button" class="wb-icon" aria-label="下一条任务" :disabled="currentIndex < 0 || currentIndex + 1 >= taskCount" @click="step(1)"><ArrowDown class="size-4" /></button>
          <button v-if="detail" type="button" class="wb-icon" aria-label="复制任务链接" @click="copy('link')"><Link2 class="size-4" /></button>
          <button ref="closeBtn" type="button" class="wb-icon" aria-label="关闭任务详情" @click="emit('close')"><X class="size-4" /></button>
        </div>
      </header>
      <div v-if="detailQuery.isLoading.value" class="p-6 los-muted" role="status">正在加载任务详情…</div>
      <div v-else-if="detailQuery.isError.value" class="p-6" role="alert">
        {{ normalizeApiError(detailQuery.error.value).message }}
        <button type="button" class="wb-button" @click="detailQuery.refetch()">重试</button>
      </div>
      <div v-else-if="detail" class="los-task-split">
        <div class="los-task-primary">
          <article class="los-task-document">
            <input v-if="editingTitle" ref="formTitle" v-model="titleDraft" class="wb-field w-full los-task-title" maxlength="300"
              aria-label="任务标题" @blur="saveTitle" @keydown.enter.prevent="saveTitle" @keydown.esc.prevent.stop="editingTitle = false" />
            <h1 v-else class="los-task-title">
              <span v-if="readOnly">{{ detail.title }}</span>
              <button v-else type="button" title="编辑任务标题" @click="editingTitle = true; nextTick(() => formTitle?.focus())">{{ detail.title }}</button>
            </h1>
        <!-- Learning Goal / Notes (Markdown + [[wikilinks]]) -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>学习目标 / 备注</h3>
            <button
              v-if="!readOnly && !editingDesc"
              type="button"
              class="wb-icon size-6!"
              aria-label="编辑学习目标与备注"
              @click="editingDesc = true"
            >
              <Pencil class="size-3.5" />
            </button>
          </div>
          <div v-if="!readOnly && editingDesc" class="mt-2 grid gap-2">
            <WikilinkTextarea
              v-model="descDraft"
              :nodes="nodes"
              :rows="4"
              aria-label="编辑学习目标与备注"
              placeholder="输入学习目标、关键点或输入 [[ 引用板块…"
              @save="saveDescription"
              @cancel="editingDesc = false; descDraft = detail.description ?? ''"
            />
            <div class="flex items-center justify-between text-[11px] text-[var(--text-muted)]">
              <span>输入 [[ 关联板块</span>
              <div class="flex gap-1.5">
                <button type="button" class="wb-button" @click="editingDesc = false; descDraft = detail.description ?? ''">
                  取消
                </button>
                <button type="button" class="wb-button wb-primary" @click="saveDescription">保存</button>
              </div>
            </div>
          </div>
          <div
            v-else
            class="mt-2 cursor-text rounded-md p-1 -m-1 text-[13px] hover:bg-[var(--bg-surface-hover)]"
            @click="!readOnly && (editingDesc = true)"
          >
            <MarkdownContent
              :text="detail.description" @open-task="emit('selectTask', $event)"
              :nodes="nodes"
              empty-placeholder="点击记录学习目标、关键点或 [[关联板块]]…"
            />
          </div>
        </section>

        <!-- Single-level Subtasks -->
        <section v-if="!detail.parentTaskId" class="drawer-section">
          <div class="drawer-section-head">
            <div class="flex items-center gap-2">
              <h3>子任务</h3>
              <span v-if="subtaskStats.total" class="wb-badge font-mono tabular-nums text-[11px] py-0.5!">
                {{ subtaskStats.done }}/{{ subtaskStats.total }}
              </span>
            </div>
            <button
              type="button"
              class="wb-icon size-6!"
              v-if="!readOnly" aria-label="新建子任务"
              @click="subtaskOpen = !subtaskOpen"
            >
              <Plus class="size-3.5" />
            </button>
          </div>

          <ul v-if="detail.subtasks.length" class="mt-2 grid gap-1">
            <li
              v-for="sub in detail.subtasks"
              :key="sub.id"
              class="group flex items-center gap-2 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <button
                type="button"
                class="task-check"
                :class="{ 'is-checked': isSubtaskDone(sub) }"
                :aria-label="isSubtaskDone(sub) ? `恢复子任务 ${sub.title}` : `完成子任务 ${sub.title}`"
                :disabled="readOnly" @click="toggleSubtask(sub)"
              >
                <Check v-if="isSubtaskDone(sub)" class="size-3" :stroke-width="2.5" />
              </button>
              <span
                class="min-w-0 flex-1 truncate text-[13px]"
                :class="{ 'line-through text-[var(--text-muted)]': isSubtaskDone(sub) }"
              >
                {{ sub.title }}
              </span>
              <button
                type="button"
                class="wb-icon size-5! opacity-0 group-hover:opacity-100"
                v-if="!readOnly" :aria-label="`删除子任务 ${sub.title}`"
                @click="handleTrashSubtask(sub)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else-if="!subtaskOpen" class="mt-1.5 text-xs text-[var(--text-muted)]">暂无子任务</p>

          <form v-if="!readOnly && subtaskOpen" class="mt-2 flex gap-1.5" @submit.prevent="submitSubtask">
            <input
              v-model="subtaskDraft"
              class="wb-field h-7 min-w-0 flex-1 text-xs"
              maxlength="300"
              placeholder="输入子任务标题，Enter 添加…"
              aria-label="子任务标题"
            />
            <button type="submit" class="wb-button wb-primary" :disabled="!subtaskDraft.trim() || createTask.isPending.value">
              添加
            </button>
          </form>
        </section>


        <section class="drawer-section">
          <ReviewSection :workspace-id="workspaceId" :task-id="detail.id" compact />
        </section>

            <EntityActivity mode="stream" entity-type="task" :workspace-id="workspaceId" :entity-id="detail.id" :nodes="nodes" :statuses="statuses"
              @open-task="emit('selectTask', $event)" />
          </article>
        </div>
        <aside class="los-task-inspector" aria-label="任务属性">
          <section class="drawer-section">
            <div class="drawer-section-head"><h3>属性</h3><span v-if="detail.archivedAt" class="wb-badge">已归档</span></div>
            <div class="los-task-property"><component :is="statusGlyph" class="size-4 shrink-0" :style="{ color: statusCategoryColorVar(currentStatus?.category) }" aria-hidden="true" />
              <ChoiceMenu v-model="statusValue" label="切换任务状态" :options="statuses.map((st) => ({ value: st.id, label: st.name }))"
                :disabled="readOnly || updateTask.isPending.value" />
            </div>
            <div class="los-task-property">
              <span class="priority-signal" :style="{ color: PRIORITY_META[detail.priority].colorVar }" aria-hidden="true">
                <i v-for="bar in 3" :key="bar" :class="{ lit: bar <= priorityBars }" :style="{ height: (4 + bar * 3) + 'px' }" />
              </span>
              <ChoiceMenu v-model="priorityValue" label="切换任务优先级"
                :options="PRIORITY_ORDER.map((value) => ({ value, label: PRIORITY_META[value].label }))" :disabled="readOnly || updateTask.isPending.value" />
            </div>
            <div class="los-task-property">
              <span class="text-[var(--text-muted)]">负责人</span>
              <span v-if="readOnly">{{ detail.assigneeDisplayName ?? '未指派' }}</span>
              <AnchoredPopover v-else ref="assigneePopover" label="选择任务负责人" :width="280" role="dialog"
                :disabled="updateTask.isPending.value" trigger-class="wb-button"
                @opened="memberSearch = ''; assigneeError = ''; members.refetch()">
                <template #trigger>{{ detail.assigneeDisplayName ?? '未指派' }}</template>
                <div class="grid gap-1 p-1">
                  <input v-model="memberSearch" type="search" class="wb-field" aria-label="搜索空间成员" placeholder="搜索姓名或邮箱" />
                  <button v-if="detail.assigneeUserId" type="button" class="wb-row" :disabled="updateTask.isPending.value" @click="setAssignee()">清除负责人</button>
                  <ul class="max-h-48 overflow-auto">
                    <li v-for="member in matchingMembers" :key="member.userId">
                      <button type="button" class="wb-row w-full" :disabled="updateTask.isPending.value"
                        :aria-pressed="member.userId === detail.assigneeUserId" @click="setAssignee(member.userId)">
                        <span class="min-w-0 flex-1 truncate text-left" :title="member.email">{{ member.displayName }}</span>
                        <Check v-if="member.userId === detail.assigneeUserId" class="size-4" />
                      </button>
                    </li>
                  </ul>
                  <p v-if="members.isFetching.value" class="px-2 text-xs">正在加载成员…</p>
                  <p v-else-if="members.isError.value || assigneeError" class="wb-error px-2 text-xs" role="alert">{{ assigneeError || normalizeApiError(members.error.value).message }}</p>
                  <p v-else-if="!matchingMembers.length" class="px-2 text-xs text-[var(--text-muted)]">没有匹配的成员</p>
                </div>
              </AnchoredPopover>
            </div>
            <button ref="dateTrigger" type="button" :disabled="readOnly" class="wb-row w-full" :aria-expanded="dateOpen" @click="openDates">
              <CalendarDays class="size-4" /> {{ detail.startDate ? formatDueDate(detail.startDate).label : '开始日期' }} → {{ detail.dueDate ? formatDueDate(detail.dueDate).label : '截止日期' }}
            </button>
            <form ref="datePopover" popover="auto" class="los-date-editor" :style="datePlacement"
              @toggle="dateOpen = $event.newState === 'open'" @submit.prevent="saveDates"
              @keydown.esc.prevent.stop="closeDates(); dateTrigger?.focus()">
              <label>开始日期 <input v-model="startDateDraft" class="wb-field" type="date" /></label>
              <label>截止日期 <input v-model="dueDateDraft" class="wb-field" type="date" /></label>
              <p v-if="dateError" class="wb-error" role="alert">{{ dateError }}</p>
              <button type="submit" class="wb-button wb-outlined" :disabled="readOnly || updateTask.isPending.value">保存日期</button>
            </form>
          </section>
          <section class="drawer-section">
            <div class="drawer-section-head"><h3>所属板块</h3>
              <NodePickerPopover
                v-if="!readOnly && !detail.parentTaskId"
                :key="detail.id"
                label="更换所属板块"
                :nodes="nodes"
                trigger-class="wb-button"
                :disabled="organizeTask.isPending.value"
                @select="changeNode"
              >
                更换
              </NodePickerPopover>
            </div>
            <RouterLink v-if="parentNode" class="wb-row" exact-active-class="los-task-node-link" :to="{ name:'node', params:{nodeId:parentNode.id} }"><Box class="size-4" /> {{ parentNode.name }}</RouterLink>
            <RouterLink v-if="primaryNode" class="wb-row" exact-active-class="los-task-node-link" :class="{ 'pl-5!': parentNode }" :to="{ name:'node', params:{nodeId:primaryNode.id} }"><Box class="size-4" /> {{ primaryNode.name }}</RouterLink>
            <span v-else class="los-muted">未归属</span>
          </section>
        <!-- Prerequisite Dependencies: Blocked by -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3 class="flex items-center gap-1.5">
              先修依赖 · Blocked by
            </h3>
            <AnchoredPopover
              v-if="!readOnly" ref="depPopover"
              :key="detail.id"
              label="添加先修依赖"
              :width="300"
              role="dialog"
              trigger-class="wb-icon size-6!"
              :disabled="addDep.isPending.value"
              @opened="openDepPicker"
            >
              <template #trigger>
                <Plus class="size-3.5" aria-hidden="true" />
              </template>
              <div class="grid gap-1.5 p-1">
                <input
                  ref="depSearchInput"
                  v-model="depQuery"
                  type="search"
                  class="wb-field h-7 text-xs"
                  placeholder="搜索同空间任务编号或标题…"
                  aria-label="搜索先修任务"
                />
                <ul v-if="depCandidates.length" class="max-h-48 overflow-auto p-0.5">
                  <li v-for="cand in depCandidates" :key="cand.id">
                    <button
                      type="button"
                      class="wb-row w-full text-xs"
                      :disabled="addDep.isPending.value"
                      @click="handleAddDependency(cand.id)"
                    >
                      <span class="shrink-0 font-mono text-[11px] text-[var(--text-muted)]">{{ cand.identifier }}</span>
                      <span class="truncate">{{ cand.title }}</span>
                    </button>
                  </li>
                </ul>
                <p v-else class="px-2 py-2 text-xs text-[var(--text-muted)]">没有可添加的同空间任务</p>
                <p v-if="depError" class="wb-error px-1 text-xs" role="alert">{{ depError }}</p>
              </div>
            </AnchoredPopover>
          </div>

          <ul v-if="detail.blockedBy.length" class="mt-2 grid gap-1.5">
            <li
              v-for="blocker in detail.blockedBy"
              :key="blocker.id"
              class="flex items-center gap-1.5 rounded-md bg-[var(--bg-surface-subtle)] px-2 py-1 text-xs"
            >
              <span
                v-if="blocker.statusCategory !== 'done' && blocker.statusCategory !== 'canceled'"
                class="blocked-pill shrink-0"
              >
                <span class="blocked-dot" /> Blocked
              </span>
              <button
                type="button"
                class="min-w-0 flex-1 truncate text-left text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="emit('selectTask', blocker.id)"
              >
                <span class="font-mono text-[11px] text-[var(--text-muted)]">{{ blocker.identifier }}</span>
                <span class="mx-1">·</span>
                <span>{{ blocker.title }}</span>
              </button>
              <button
                type="button"
                class="wb-icon size-5! los-hover-action"
                v-if="!readOnly" :aria-label="`移除先修依赖 ${blocker.identifier}`"
                @click="handleRemoveDependency(blocker.id)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else class="mt-1.5 text-xs text-[var(--text-muted)]">无先修阻塞任务</p>
        </section>

        <!-- Linked Nodes -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>关联板块</h3>
            <NodePickerPopover v-if="!readOnly" :key="detail.id" label="添加关联板块" :nodes="availableLinkNodes"
              trigger-class="wb-icon size-6!" :disabled="addLinkedNode.isPending.value" @select="handleAddLinkedNode">
              <Plus class="size-3.5" aria-hidden="true" />
            </NodePickerPopover>
          </div>

          <ul v-if="detail.linkedNodes.length" class="mt-2 grid gap-1">
            <li
              v-for="ln in detail.linkedNodes"
              :key="ln.nodeId"
              class="flex items-center gap-2 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <button
                type="button"
                class="flex min-w-0 flex-1 items-center gap-1.5 text-left text-[13px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
                @click="router.push({ name: 'node', params: { nodeId: ln.nodeId } })"
              >
                <Link2 class="size-3.5 shrink-0 text-[var(--text-muted)]" />
                <span class="truncate">{{ ln.nodeName }}</span>
              </button>
              <button
                type="button"
                class="wb-icon size-5! los-hover-action"
                v-if="!readOnly" :aria-label="`移除关联板块 ${ln.nodeName}`"
                @click="handleRemoveLinkedNode(ln.nodeId)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else class="mt-1.5 text-xs text-[var(--text-muted)]">暂无关联板块</p>
        </section>

        <!-- Learning Resources / Notes -->
        <section class="drawer-section">
          <div class="drawer-section-head">
            <h3>学习资料 / 笔记</h3>
            <div v-if="!readOnly" class="flex items-center gap-1">
              <button
                type="button"
                class="wb-button px-2 py-0.5 text-[11px]"
                @click="notionSearchOpen = true"
              >
                Notion
              </button>
              <QuickResourcePopover :key="detail.id" label="添加学习资料" trigger-class="wb-icon size-6!"
                :disabled="createResource.isPending.value" :save="submitResource">
                <Plus class="size-3.5" aria-hidden="true" />
              </QuickResourcePopover>
            </div>
          </div>

          <ul v-if="resources.length" class="mt-2 grid gap-1">
            <li
              v-for="res in resources"
              :key="res.id"
              class="flex items-center gap-1.5 rounded-md px-1 py-1 hover:bg-[var(--bg-surface-hover)]"
            >
              <component
                :is="res.resourceType === 'note' ? FileText : Globe"
                class="size-3.5 shrink-0 text-[var(--text-muted)]"
              />
              <a
                :href="safeHttpUrl(res.url)"
                target="_blank"
                rel="noopener noreferrer"
                class="flex min-w-0 flex-1 items-center gap-1 text-[13px] text-[var(--text-secondary)] hover:text-[var(--text-primary)]"
              >
                <span class="truncate">{{ res.title }}</span>
                <ArrowUpRight class="size-3 shrink-0 text-[var(--text-muted)]" />
              </a>
              <button
                v-if="isNotionResourceUrl(res.url)"
                type="button"
                class="rounded px-1.5 py-0.5 text-[11px] text-[var(--accent)] hover:underline"
                @click="previewResourceId = res.id"
              >
                预览大纲
              </button>
              <button
                type="button"
                class="wb-icon size-5! los-hover-action"
                v-if="!readOnly" :aria-label="`删除资料 ${res.title}`"
                @click="handleDeleteResource(res.id)"
              >
                <X class="size-3" />
              </button>
            </li>
          </ul>
          <p v-else class="mt-1.5 text-xs text-[var(--text-muted)]">暂无学习资料</p>
        </section>
      <footer v-if="!readOnly" class="los-task-lifecycle">
        <button
          type="button"
          class="wb-button"
          @click="notionArchiveOpen = true"
        >
          <FileText class="size-3.5" />
          归档到 Notion
        </button>
        <button type="button" class="wb-button" @click="handleToggleArchive">
          <ArchiveRestore v-if="detail.archivedAt" class="size-3.5" />
          <Archive v-else class="size-3.5" />
          {{ detail.archivedAt ? '取消归档' : '归档' }}
        </button>
        <button type="button" class="wb-button wb-error" @click="handleTrash">
          <Trash2 class="size-3.5" />
          移入回收站
        </button>
      </footer>

      <NotionArchiveModal
        :open="notionArchiveOpen"
        :workspace-id="workspaceId"
        :task-id="detail.id"
        :task-title="detail.title"
        @close="notionArchiveOpen = false"
      />
      <NotionSearchModal
        :open="notionSearchOpen"
        :workspace-id="workspaceId"
        :task-id="detail.id"
        @close="notionSearchOpen = false"
      />
      <NotionPreviewModal
        :open="Boolean(previewResourceId)"
        :workspace-id="workspaceId"
        :resource-id="previewResourceId"
        @close="previewResourceId = null"
      />

        </aside>
      </div>
    </div>
  </section>
</template>

<style scoped>
.los-task-header { min-height: 38px; height: 38px; padding-block: 0; }
.compact-task-path { display: flex; align-items: center; gap: 3px; min-width: 0; }
.back-to-list { flex-shrink: 0; }
.task-crumb { background: var(--bg-surface-subtle); }
.task-crumb:hover { background: var(--accent-soft); }
.priority-signal { display: inline-flex; width: 16px; height: 15px; flex: none; align-items: end; gap: 2px; }
.priority-signal i { width: 3px; background: var(--border-strong); border-radius: 2px; }
.priority-signal i.lit { background: currentColor; }
@media (max-width: 580px) {
  .back-to-list span, .los-copy-feedback { position: absolute; inline-size: 1px; block-size: 1px; overflow: hidden; clip-path: inset(50%); }
  .los-task-controls { gap: 1px; }
}
</style>
